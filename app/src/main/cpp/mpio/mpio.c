#define _GNU_SOURCE
#define _FILE_OFFSET_BITS 64
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <inttypes.h>
#include <stdbool.h>
#include <ctype.h>
#include <unistd.h>
#include <fcntl.h>
#include <dirent.h>
#include <sys/stat.h>
#include <sys/statvfs.h>
#include <sys/sendfile.h>
#include <sys/xattr.h>
#include <sys/syscall.h>
#include <sys/types.h>
#include <sys/time.h>
#include <time.h>
#include <utime.h>
#include <errno.h>
#include <signal.h>
#include <dlfcn.h>
#include <regex.h>
#include <fnmatch.h>
#include <pwd.h>
#include <grp.h>

#define BUFFER_SIZE (1024 * 1024)
#define COPY_CHUNK_SIZE (1024 * 1024)
#define SYNC_WINDOW_SIZE (2 * 1024 * 1024)

#ifndef SYNC_FILE_RANGE_WAIT_BEFORE
#define SYNC_FILE_RANGE_WAIT_BEFORE 1
#endif
#ifndef SYNC_FILE_RANGE_WRITE
#define SYNC_FILE_RANGE_WRITE 2
#endif
#ifndef SYNC_FILE_RANGE_WAIT_AFTER
#define SYNC_FILE_RANGE_WAIT_AFTER 4
#endif

_Static_assert(sizeof(off_t) >= 8, "mpio requires 64-bit file offsets");

static volatile sig_atomic_t g_cancelled = 0;
static char g_io_buffer[BUFFER_SIZE];

static void sig_handler(int sig) {
    (void)sig;
    g_cancelled = 1;
}

static uint64_t current_time_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000ULL + (uint64_t)(ts.tv_nsec / 1000000ULL);
}

static int mpio_sync_file_range(int fd, off_t offset, off_t nbytes, unsigned int flags) {
    typedef int (*sfr_fn)(int, off64_t, off64_t, unsigned int);
    static int resolved = 0;
    static sfr_fn fn = NULL;
    if (!resolved) {
        fn = (sfr_fn)dlsym(RTLD_DEFAULT, "sync_file_range");
        resolved = 1;
    }
    if (!fn) {
        errno = ENOSYS;
        return -1;
    }
    return fn(fd, (off64_t)offset, (off64_t)nbytes, flags);
}

#if !defined(read) && !defined(write)
static ssize_t mpio_copy_file_range(int sfd, int dfd, size_t len) {
#ifdef __NR_copy_file_range
    return (ssize_t)syscall(__NR_copy_file_range, sfd, NULL, dfd, NULL, len, 0U);
#else
    (void)sfd;
    (void)dfd;
    (void)len;
    errno = ENOSYS;
    return -1;
#endif
}
#endif

// Bypass shared storage's FUSE layer for direct filesystem I/O when running as root.
static int resolve_fast_path(const char *in, char *out, size_t out_size) {
    // Resolve parent aliases such as /sdcard and /storage/self/primary, but
    // never follow the final symlink (recursive copies preserve symlinks).
    char parent[4096];
    char real_parent[4096];
    char resolved[4096];
    if (strlen(in) >= sizeof(parent)) {
        errno = ENAMETOOLONG;
        return -1;
    }
    const char *slash = strrchr(in, '/');
    const char *name = slash ? slash + 1 : in;
    if (!slash) snprintf(parent, sizeof(parent), ".");
    else if (slash == in) snprintf(parent, sizeof(parent), "/");
    else snprintf(parent, sizeof(parent), "%.*s", (int)(slash - in), in);
    if (realpath(parent, real_parent)) {
        int len = snprintf(resolved, sizeof(resolved), "%s%s%s", real_parent,
                           strcmp(real_parent, "/") == 0 ? "" : "/", name);
        if (len < 0 || (size_t)len >= sizeof(resolved)) {
            errno = ENAMETOOLONG;
            return -1;
        }
        in = resolved;
    }
    int len;
    if (geteuid() == 0 && strncmp(in, "/storage/emulated/", 18) == 0) {
        len = snprintf(out, out_size, "/data/media/%s", in + 18);
    } else if (geteuid() == 0 && strcmp(in, "/storage/emulated") == 0) {
        len = snprintf(out, out_size, "/data/media");
    } else {
        len = snprintf(out, out_size, "%s", in);
    }
    if (len < 0 || (size_t)len >= out_size) {
        errno = ENAMETOOLONG;
        return -1;
    }
    return 0;
}

typedef struct {
    uint64_t files;
    uint64_t dirs;
    uint64_t bytes;
    uint64_t hidden;
    uint64_t errors;
} ScanStats;

static bool virtual_filesystem(const char *path) {
    static const char *roots[] = {
        "/proc", "/sys", "/dev", "/acct", "/config", "/d", "/linkerconfig", "/data_mirror",
        "/mnt/runtime", "/mnt/androidwritable", "/mnt/installer", "/mnt/pass_through", "/mnt/user"
    };
    for (size_t i = 0; i < sizeof(roots) / sizeof(roots[0]); i++) {
        size_t len = strlen(roots[i]);
        if (strncmp(path, roots[i], len) == 0 && (path[len] == '\0' || path[len] == '/')) return true;
    }
    return false;
}

static void scan_fd_recursive(int dfd, int root_kind, int depth, ScanStats *stats,
                              uint64_t deadline_ms, uint64_t *ticks, bool *timed_out);

static void scan_recursive(const char *path, ScanStats *stats, bool root) {
    if (g_cancelled) return;
    struct stat st;
    if (lstat(path, &st) != 0) { stats->errors++; return; }
    const char *name = strrchr(path, '/');
    if (!root && (name ? name[1] : path[0]) == '.') stats->hidden++;

    if (S_ISDIR(st.st_mode)) {
        stats->dirs++;
        if (virtual_filesystem(path)) return;
        int root_fd = open(path, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        if (root_fd < 0) { stats->errors++; return; }
        int root_kind = (strcmp(path, "/") == 0) ? 1 : (strcmp(path, "/mnt") == 0 ? 2 : 0);
        uint64_t ticks = 0ULL;
        bool timed_out = false;
        scan_fd_recursive(root_fd, root_kind, 0, stats, 0ULL, &ticks, &timed_out);
    } else if (S_ISREG(st.st_mode)) {
        stats->files++;
        stats->bytes += (uint64_t)st.st_size;
    } else {
        // Symlink or special
        stats->files++;
    }
}

static int do_scan(int count, char *paths[]) {
    ScanStats total = {0};
    uint64_t t0 = current_time_ms();
    printf("MPIO_PID %ld\n", (long)getpid());
    fflush(stdout);
    for (int i = 0; i < count; i++) {
        if (g_cancelled) break;
        char fast_path[4096];
        if (resolve_fast_path(paths[i], fast_path, sizeof(fast_path)) != 0) return 1;
        ScanStats item_stats = {0};
        scan_recursive(fast_path, &item_stats, true);
        total.files += item_stats.files;
        total.dirs += item_stats.dirs;
        total.bytes += item_stats.bytes;
        total.hidden += item_stats.hidden;
        total.errors += item_stats.errors;
        printf("ITEM_RESULT idx=%d files=%" PRIu64 " dirs=%" PRIu64 " bytes=%" PRIu64 " hidden=%" PRIu64 " errors=%" PRIu64 "\n",
               i, item_stats.files, item_stats.dirs, item_stats.bytes, item_stats.hidden, item_stats.errors);
        fflush(stdout);
    }
    uint64_t elapsed = current_time_ms() - t0;
    if (g_cancelled) {
        printf("CANCELLED\n");
        fflush(stdout);
        return 1;
    }
    printf("SCAN_RESULT files=%" PRIu64 " dirs=%" PRIu64 " bytes=%" PRIu64 " hidden=%" PRIu64 " errors=%" PRIu64 " ms=%" PRIu64 "\n",
           total.files, total.dirs, total.bytes, total.hidden, total.errors, elapsed);
    fflush(stdout);
    return 0;
}

typedef struct {
    uint64_t done_files;
    uint64_t done_bytes;
    uint64_t last_report_ms;
    uid_t dst_uid;
    gid_t dst_gid;
    bool is_shared_storage;
    bool is_recursive_batch;
    uint64_t unsynced_small_bytes;
    uint32_t unsynced_small_files;
} CopyContext;

static void report_copy_progress(CopyContext *ctx, const char *cur_name, bool force) {
    uint64_t now = current_time_ms();
    if (!force && (now - ctx->last_report_ms < 40)) {
        return;
    }
    ctx->last_report_ms = now;
    printf("PROGRESS %" PRIu64 " %" PRIu64 " ", ctx->done_files, ctx->done_bytes);
    // Filenames must not inject extra result/PID lines into the protocol.
    if (cur_name) {
        for (const char *p = cur_name; *p; p++) putchar(*p == '\n' || *p == '\r' ? ' ' : *p);
    }
    putchar('\n');
    fflush(stdout);
}

static void copy_selinux_xattr_fd(int sfd, int dfd) {
    char ctx_buf[512];
    int saved = errno;
    ssize_t n = fgetxattr(sfd, "security.selinux", ctx_buf, sizeof(ctx_buf));
    if (n > 0) {
        (void)fsetxattr(dfd, "security.selinux", ctx_buf, (size_t)n, 0);
    }
    errno = saved;
}

static void copy_selinux_xattr_path(const char *src, const char *dst) {
    char ctx_buf[512];
    int saved = errno;
    ssize_t n = lgetxattr(src, "security.selinux", ctx_buf, sizeof(ctx_buf));
    if (n > 0) {
        (void)lsetxattr(dst, "security.selinux", ctx_buf, (size_t)n, 0);
    }
    errno = saved;
}

static int apply_times_fd(int dfd, const char *dst, const struct stat *st) {
    struct timespec ts[2];
    ts[0] = st->st_atim;
    ts[1] = st->st_mtim;
    if (futimens(dfd, ts) == 0) return 0;
    if (errno == ENOSYS) {
        struct utimbuf times;
        times.actime = st->st_atime;
        times.modtime = st->st_mtime;
        return utime(dst, &times);
    }
    return -1;
}

static int flush_fd_interruptible(int fd, bool full_sync) {
    for (;;) {
        int rc = full_sync ? fsync(fd) : fdatasync(fd);
        if (rc == 0) return 0;
        if (errno != EINTR) return -1;
        if (g_cancelled) {
            errno = ECANCELED;
            return -1;
        }
    }
}

static int wait_sync_range_interruptible(int fd, off_t offset, off_t nbytes, unsigned int flags) {
    for (;;) {
        if (mpio_sync_file_range(fd, offset, nbytes, flags) == 0) return 0;
        if (errno != EINTR) return -1;
        if (g_cancelled) {
            errno = ECANCELED;
            return -1;
        }
    }
}

static int copy_single_file(const char *src, const char *dst, struct stat *st, CopyContext *ctx) {
    if (g_cancelled) {
        errno = ECANCELED;
        return -1;
    }
    int sfd = open(src, O_RDONLY | O_CLOEXEC);
    if (sfd < 0) return -1;
    int dfd = -1;
    bool dst_modified = false;
    uint64_t copied = 0;
    uint64_t reported = 0;
    uint64_t wb_off = 0;
    uint64_t synced_off = 0;
    struct stat dst_st;

    // Use the opened source, not potentially stale path attributes.
    if (fstat(sfd, st) != 0) goto fail;
    if (!S_ISREG(st->st_mode) || st->st_size < 0) {
        errno = EINVAL;
        goto fail;
    }

    uint64_t total_size = (uint64_t)st->st_size;
    bool large_file = (total_size >= SYNC_WINDOW_SIZE);
    mode_t mode = st->st_mode & 07777;
    // Do not truncate until we know this is a different regular file. A
    // hardlink or storage alias of the source must never destroy the source.
    dfd = open(dst, O_WRONLY | O_CREAT | O_CLOEXEC, mode | 0644);
    if (dfd < 0) goto fail;
    if (fstat(dfd, &dst_st) != 0) goto fail;
    if (!S_ISREG(dst_st.st_mode)
            || (st->st_dev == dst_st.st_dev && st->st_ino == dst_st.st_ino)) {
        errno = EINVAL;
        goto fail;
    }
    if (ftruncate(dfd, 0) != 0) goto fail;
    dst_modified = true;

    (void)posix_fadvise(sfd, 0, 0, POSIX_FADV_SEQUENTIAL);

    const char *bname = strrchr(dst, '/');
    bname = bname ? bname + 1 : dst;

#if !defined(read) && !defined(write)
    bool try_cfr = (total_size > 0);
    bool try_sendfile = (total_size > 0);
#endif
    bool sfr_ok = true;

    while (copied < total_size) {
        if (g_cancelled) {
            errno = ECANCELED;
            goto fail;
        }
        uint64_t rem = total_size - copied;
        size_t chunk = rem > (uint64_t)COPY_CHUNK_SIZE ? (size_t)COPY_CHUNK_SIZE : (size_t)rem;

#if !defined(read) && !defined(write)
        if (try_cfr) {
            ssize_t c = mpio_copy_file_range(sfd, dfd, chunk);
            if (c > 0) {
                copied += (uint64_t)c;
                goto check_window;
            }
            if (c < 0) {
                if (errno == EINTR) continue;
                if (errno == ENOSYS || errno == EXDEV || errno == EINVAL
                        || errno == EOPNOTSUPP || errno == EPERM) {
                    try_cfr = false;
                } else {
                    goto fail;
                }
            } else {
                try_cfr = false;
            }
        }
        if (try_sendfile) {
            ssize_t sf = sendfile(dfd, sfd, NULL, chunk);
            if (sf > 0) {
                copied += (uint64_t)sf;
                goto check_window;
            }
            if (sf < 0) {
                if (errno == EINTR) continue;
                if (errno == ENOSYS || errno == EINVAL || errno == EOPNOTSUPP
                        || errno == ESPIPE || errno == EPERM) {
                    try_sendfile = false;
                } else {
                    goto fail;
                }
            } else {
                try_sendfile = false;
            }
        }
#endif
        {
            ssize_t n = read(sfd, g_io_buffer, chunk < sizeof(g_io_buffer) ? chunk : sizeof(g_io_buffer));
            if (n < 0) {
                if (errno == EINTR) continue;
                goto fail;
            }
            if (n == 0) {
                // Unexpected early EOF while copied < total_size.
                break;
            }
            ssize_t written = 0;
            while (written < n) {
                if (g_cancelled) {
                    errno = ECANCELED;
                    goto fail;
                }
                ssize_t w = write(dfd, g_io_buffer + written, (size_t)(n - written));
                if (w < 0) {
                    if (errno == EINTR) continue;
                    goto fail;
                }
                if (w == 0) {
                    errno = EIO;
                    goto fail;
                }
                written += w;
                copied += (uint64_t)w;
            }
        }

#if !defined(read) && !defined(write)
    check_window:
#endif
        // Sliding writeback window for large files: pace progress strictly by
        // disk-committed bytes, keeping reported < total_size until close(dfd).
        if (large_file && copied - wb_off >= SYNC_WINDOW_SIZE) {
            if (sfr_ok) {
                if (mpio_sync_file_range(dfd, (off_t)wb_off, (off_t)(copied - wb_off),
                                         SYNC_FILE_RANGE_WRITE) == 0) {
                    if (wb_off > synced_off) {
                        if (wait_sync_range_interruptible(
                                dfd, (off_t)synced_off, (off_t)(wb_off - synced_off),
                                SYNC_FILE_RANGE_WAIT_BEFORE | SYNC_FILE_RANGE_WRITE
                                | SYNC_FILE_RANGE_WAIT_AFTER) != 0) {
                            if (errno == ENOSYS || errno == EINVAL || errno == EOPNOTSUPP) {
                                sfr_ok = false;
                            } else {
                                goto fail;
                            }
                        } else {
                            (void)posix_fadvise(dfd, (off_t)synced_off,
                                                (off_t)(wb_off - synced_off), POSIX_FADV_DONTNEED);
                            synced_off = wb_off;
                        }
                    }
                } else if (errno == ENOSYS || errno == EINVAL || errno == EOPNOTSUPP) {
                    sfr_ok = false;
                } else if (errno != EINTR) {
                    goto fail;
                }
            }
            if (!sfr_ok) {
                if (flush_fd_interruptible(dfd, false) != 0) goto fail;
                (void)posix_fadvise(dfd, (off_t)synced_off,
                                    (off_t)(copied - synced_off), POSIX_FADV_DONTNEED);
                synced_off = copied;
            }
            wb_off = copied;
            if (synced_off > 0 && total_size > 0) {
                uint64_t cap = synced_off < total_size ? synced_off : (total_size - 1);
                if (cap > reported) {
                    ctx->done_bytes += (cap - reported);
                    reported = cap;
                    report_copy_progress(ctx, bname, false);
                }
            }
        }
    }

    // Drain any remaining source read check when total_size == 0 or source grew/shrank.
    struct stat final_src;
    if (fstat(sfd, &final_src) != 0 || fstat(dfd, &dst_st) != 0) goto fail;
    if (copied != total_size || final_src.st_size != st->st_size
            || final_src.st_mtim.tv_sec != st->st_mtim.tv_sec
            || final_src.st_mtim.tv_nsec != st->st_mtim.tv_nsec
            || final_src.st_ctim.tv_sec != st->st_ctim.tv_sec
            || final_src.st_ctim.tv_nsec != st->st_ctim.tv_nsec
            || dst_st.st_size != st->st_size) {
        errno = EIO;
        goto fail;
    }

    if (apply_times_fd(dfd, dst, st) != 0) goto fail;

    if (ctx->is_shared_storage && geteuid() == 0) {
        if (fchown(dfd, ctx->dst_uid, ctx->dst_gid) != 0 || fchmod(dfd, 0660) != 0) goto fail;
    } else {
        if (fchmod(dfd, mode) != 0) goto fail;
    }

    if (geteuid() == 0 && !ctx->is_shared_storage) {
        copy_selinux_xattr_fd(sfd, dfd);
    }

    // Amortize fsync across tiny files inside recursive directory copies so
    // copying thousands of small files avoids per-file journal stalls, while
    // always syncing single files and large files durably before reporting 100%.
    bool need_fsync = large_file || !ctx->is_recursive_batch;
    if (!need_fsync) {
        (void)mpio_sync_file_range(dfd, 0, (off_t)copied, SYNC_FILE_RANGE_WRITE);
        ctx->unsynced_small_bytes += copied;
        ctx->unsynced_small_files++;
        if (ctx->unsynced_small_bytes >= SYNC_WINDOW_SIZE || ctx->unsynced_small_files >= 128) {
            need_fsync = true;
        }
    }
    if (need_fsync) {
        if (flush_fd_interruptible(dfd, true) != 0) goto fail;
        ctx->unsynced_small_bytes = 0;
        ctx->unsynced_small_files = 0;
    }
    if (large_file) {
        (void)posix_fadvise(dfd, 0, 0, POSIX_FADV_DONTNEED);
    }

    if (g_cancelled) {
        errno = ECANCELED;
        goto fail;
    }
    int close_result = close(dfd);
    dfd = -1; // Linux closes the fd even when close reports an error; never retry.
    if (close_result != 0) goto fail;
    close_result = close(sfd);
    sfd = -1;
    if (close_result != 0) goto fail;

    // Re-apply timestamps only unnecessary on Linux since fchmod/fsync kept futimens,
    // and now report final committed bytes so 100% coincides with durable completion.
    if (copied > reported) {
        ctx->done_bytes += (copied - reported);
    }
    ctx->done_files++;
    report_copy_progress(ctx, bname, false);
    return 0;

fail: {
        int saved_errno = errno;
        if (sfd >= 0) close(sfd);
        if (dfd >= 0) close(dfd);
        if (dst_modified) unlink(dst);
        fprintf(stderr, "Copy failed from %s to %s: %s\n", src, dst, strerror(saved_errno));
        errno = saved_errno;
        return -1;
    }
}

static int copy_recursive_depth(const char *src, const char *dst, CopyContext *ctx, int depth) {
    if (g_cancelled) {
        errno = ECANCELED;
        return -1;
    }
    if (depth > 96) {
        errno = ELOOP;
        return -1;
    }
    struct stat st;
    if (lstat(src, &st) != 0) return -1;

    if (S_ISDIR(st.st_mode)) {
        ctx->is_recursive_batch = true;
        bool shared_root = ctx->is_shared_storage && geteuid() == 0;
        mode_t dir_mode = shared_root ? 02770 : ((st.st_mode & 07777) | 0755);
        if (mkdir(dst, dir_mode) != 0) {
            if (errno != EEXIST) return -1;
        }
        struct stat dst_st;
        if (stat(dst, &dst_st) != 0) return -1;
        if (!S_ISDIR(dst_st.st_mode)
                || (st.st_dev == dst_st.st_dev && st.st_ino == dst_st.st_ino)) {
            errno = EINVAL;
            return -1;
        }
        if (shared_root) {
            if (chown(dst, ctx->dst_uid, ctx->dst_gid) != 0 || chmod(dst, 02770) != 0) return -1;
        }

        DIR *dir = opendir(src);
        if (!dir) return -1;
        char *sub_src = malloc(4096);
        char *sub_dst = malloc(4096);
        if (!sub_src || !sub_dst) {
            free(sub_src);
            free(sub_dst);
            closedir(dir);
            errno = ENOMEM;
            return -1;
        }
        int result = 0;
        for (;;) {
            if (g_cancelled) {
                errno = ECANCELED;
                result = -1;
                break;
            }
            errno = 0;
            struct dirent *entry = readdir(dir);
            if (!entry) {
                if (errno != 0) result = -1;
                break;
            }
            if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;
            int src_len = snprintf(sub_src, 4096, "%s/%s", src, entry->d_name);
            int dst_len = snprintf(sub_dst, 4096, "%s/%s", dst, entry->d_name);
            if (src_len < 0 || src_len >= 4096 || dst_len < 0 || dst_len >= 4096) {
                errno = ENAMETOOLONG;
                result = -1;
                break;
            }
            if (copy_recursive_depth(sub_src, sub_dst, ctx, depth + 1) != 0) {
                result = -1;
                break;
            }
        }
        int saved_errno = errno;
        free(sub_src);
        free(sub_dst);
        if (closedir(dir) != 0 && result == 0) return -1;
        if (result != 0) {
            errno = saved_errno;
            return -1;
        }

        struct timespec ts[2] = { st.st_atim, st.st_mtim };
        if (utimensat(AT_FDCWD, dst, ts, AT_SYMLINK_NOFOLLOW) != 0) {
            if (errno == ENOSYS) {
                struct utimbuf times;
                times.actime = st.st_atime;
                times.modtime = st.st_mtime;
                if (utime(dst, &times) != 0) return -1;
            } else {
                return -1;
            }
        }

        if (shared_root) {
            if (chown(dst, ctx->dst_uid, ctx->dst_gid) != 0 || chmod(dst, 02770) != 0) return -1;
        } else {
            if (chmod(dst, st.st_mode & 07777) != 0) return -1;
            if (geteuid() == 0) copy_selinux_xattr_path(src, dst);
        }
    } else if (S_ISREG(st.st_mode)) {
        return copy_single_file(src, dst, &st, ctx);
    } else if (S_ISLNK(st.st_mode)) {
        char link_target[4096];
        ssize_t len = readlink(src, link_target, sizeof(link_target) - 1);
        if (len < 0) return -1;
        if ((size_t)len == sizeof(link_target) - 1) {
            errno = ENAMETOOLONG;
            return -1;
        }
        struct stat dst_st;
        if (lstat(dst, &dst_st) == 0) {
            if (st.st_dev == dst_st.st_dev && st.st_ino == dst_st.st_ino) {
                errno = EINVAL;
                return -1;
            }
        } else if (errno != ENOENT) return -1;
        link_target[len] = '\0';
        if (unlink(dst) != 0 && errno != ENOENT) return -1;
        if (symlink(link_target, dst) != 0) return -1;
        if (ctx->is_shared_storage && geteuid() == 0 && lchown(dst, ctx->dst_uid, ctx->dst_gid) != 0) return -1;
        ctx->done_files++;
    } else {
        errno = ENOTSUP;
        return -1;
    }
    return 0;
}

static int copy_recursive(const char *src, const char *dst, CopyContext *ctx) {
    return copy_recursive_depth(src, dst, ctx, 0);
}

static int mkdir_p(const char *dir_path, uid_t uid, gid_t gid, bool is_shared) {
    bool shared_root = is_shared && geteuid() == 0;
    char tmp[4096];
    snprintf(tmp, sizeof(tmp), "%s", dir_path);
    size_t len = strlen(tmp);
    if (len == 0) return 0;
    if (tmp[len - 1] == '/') tmp[len - 1] = '\0';
    for (char *p = tmp + 1; *p; p++) {
        if (*p == '/') {
            *p = '\0';
            int result = mkdir(tmp, shared_root ? 02770 : 0755);
            if (result != 0 && errno != EEXIST) return -1;
            if (result == 0 && shared_root) {
                if (chown(tmp, uid, gid) != 0 || chmod(tmp, 02770) != 0) return -1;
            }
            *p = '/';
        }
    }
    int result = mkdir(tmp, shared_root ? 02770 : 0755);
    if (result != 0 && errno != EEXIST) return -1;
    if (result == 0 && shared_root) {
        if (chown(tmp, uid, gid) != 0 || chmod(tmp, 02770) != 0) return -1;
    }
    return 0;
}

static int prepare_copy_pair(const char *src, const char *dst,
                             char *fast_src, size_t fast_src_cap,
                             char *fast_dst, size_t fast_dst_cap,
                             CopyContext *ctx) {
    if (!src || !dst || src[0] == '\0' || dst[0] == '\0') {
        errno = EINVAL;
        return -1;
    }
    if (resolve_fast_path(src, fast_src, fast_src_cap) != 0
            || resolve_fast_path(dst, fast_dst, fast_dst_cap) != 0) {
        return -1;
    }
    if (strcmp(fast_dst, "/") == 0) {
        errno = EINVAL;
        return -1;
    }

    // Reject directory copies/moves into themselves (also through symlink aliases).
    char real_src[4096];
    struct stat src_st;
    if (lstat(fast_src, &src_st) != 0) return -1;
    if (S_ISDIR(src_st.st_mode)) {
        if (!realpath(fast_src, real_src)) return -1;
        char ancestor[4096];
        char real_ancestor[4096];
        snprintf(ancestor, sizeof(ancestor), "%s", fast_dst);
        while (!realpath(ancestor, real_ancestor)) {
            if (errno != ENOENT) return -1;
            char *parent_slash = strrchr(ancestor, '/');
            if (!parent_slash) {
                snprintf(ancestor, sizeof(ancestor), ".");
            } else if (parent_slash == ancestor) {
                ancestor[1] = '\0';
            } else {
                *parent_slash = '\0';
            }
        }
        size_t src_len = strlen(real_src);
        if (strcmp(real_src, real_ancestor) == 0
                || (strncmp(real_src, real_ancestor, src_len) == 0
                    && (real_ancestor[src_len] == '/' || strcmp(real_src, "/") == 0))) {
            errno = EINVAL;
            return -1;
        }
    }

    ctx->is_shared_storage = (geteuid() == 0
            && (strncmp(fast_dst, "/data/media/", 12) == 0
                || strncmp(fast_dst, "/storage/emulated/", 18) == 0));

    char dst_parent[4096];
    snprintf(dst_parent, sizeof(dst_parent), "%s", fast_dst);
    char *slash = strrchr(dst_parent, '/');
    if (slash && slash != dst_parent) {
        *slash = '\0';
        if (ctx->is_shared_storage) {
            char walk[4096];
            snprintf(walk, sizeof(walk), "%s", dst_parent);
            struct stat pst;
            bool found_owner = false;
            for (;;) {
                if (stat(walk, &pst) == 0) {
                    ctx->dst_uid = pst.st_uid;
                    ctx->dst_gid = pst.st_gid;
                    found_owner = true;
                    break;
                }
                char *p_slash = strrchr(walk, '/');
                if (!p_slash || p_slash == walk) break;
                *p_slash = '\0';
            }
            if (!found_owner) {
                // Fallback Android shared storage ownership: media_rw (1023:1023).
                ctx->dst_uid = 1023;
                ctx->dst_gid = 1023;
            }
        }
        if (mkdir_p(dst_parent, ctx->dst_uid, ctx->dst_gid, ctx->is_shared_storage) != 0) return -1;
    }
    return 0;
}

static int do_copy(const char *src, const char *dst) {
    char fast_src[4096];
    char fast_dst[4096];
    CopyContext ctx = {0};
    uint64_t t0 = current_time_ms();
    int result = -1;
    printf("MPIO_PID %ld\n", (long)getpid());
    report_copy_progress(&ctx, src, true);
    if (prepare_copy_pair(src, dst, fast_src, sizeof(fast_src),
                          fast_dst, sizeof(fast_dst), &ctx) != 0) goto finished;

    result = copy_recursive(fast_src, fast_dst, &ctx);
finished:;
    int saved_errno = errno;
    report_copy_progress(&ctx, "", true);
    uint64_t elapsed = current_time_ms() - t0;

    if (g_cancelled) {
        printf("CANCELLED done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    if (result != 0) {
        fprintf(stderr, "Copy failed from %s to %s: %s\n", src, dst, strerror(saved_errno));
        printf("COPY_ERROR errno=%d done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               saved_errno, ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    printf("COPY_DONE done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
           ctx.done_files, ctx.done_bytes, elapsed);
    fflush(stdout);
    return 0;
}

typedef struct {
    uint64_t done_items;
    uint64_t last_report_ms;
} DeleteContext;

static void report_delete_progress(DeleteContext *ctx, const char *cur_name, bool force) {
    uint64_t now = current_time_ms();
    if (!force && (now - ctx->last_report_ms < 40)) {
        return;
    }
    ctx->last_report_ms = now;
    printf("DEL_PROGRESS %" PRIu64 " ", ctx->done_items);
    if (cur_name) {
        for (const char *p = cur_name; *p; p++) putchar(*p == '\n' || *p == '\r' ? ' ' : *p);
    }
    putchar('\n');
    fflush(stdout);
}

static int delete_recursive_depth(const char *path, DeleteContext *ctx, int depth) {
    if (g_cancelled) { errno = ECANCELED; return -1; }
    if (depth > 128) { errno = ELOOP; return -1; }
    struct stat st;
    if (lstat(path, &st) != 0) return errno == ENOENT ? 0 : -1;

    if (S_ISDIR(st.st_mode)) {
        DIR *dir = opendir(path);
        if (!dir) return -1;
        char *subpath = malloc(4096);
        if (!subpath) {
            closedir(dir);
            errno = ENOMEM;
            return -1;
        }
        int result = 0;
        for (;;) {
            if (g_cancelled) { errno = ECANCELED; result = -1; break; }
            errno = 0;
            struct dirent *entry = readdir(dir);
            if (!entry) { if (errno != 0) result = -1; break; }
            if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;
            int len = snprintf(subpath, 4096, "%s/%s", path, entry->d_name);
            if (len < 0 || len >= 4096) {
                errno = ENAMETOOLONG; result = -1; break;
            }
            if (delete_recursive_depth(subpath, ctx, depth + 1) != 0) { result = -1; break; }
        }
        int saved_errno = errno;
        free(subpath);
        if (closedir(dir) != 0 && result == 0) return -1;
        if (result != 0) { errno = saved_errno; return -1; }
        if (g_cancelled) { errno = ECANCELED; return -1; }
        if (rmdir(path) != 0 && errno != ENOENT) return -1;
    } else {
        if (unlink(path) != 0 && errno != ENOENT) return -1;
    }
    ctx->done_items++;
    report_delete_progress(ctx, path, false);
    return 0;
}

static int delete_recursive(const char *path, DeleteContext *ctx) {
    return delete_recursive_depth(path, ctx, 0);
}

static int move_single_item(const char *src, const char *dst,
                            uint64_t exp_files, uint64_t exp_bytes,
                            CopyContext *ctx) {
    if (g_cancelled) {
        errno = ECANCELED;
        return -1;
    }
    char fast_src[4096];
    char fast_dst[4096];
    if (prepare_copy_pair(src, dst, fast_src, sizeof(fast_src),
                          fast_dst, sizeof(fast_dst), ctx) != 0) {
        return -1;
    }
    if (strcmp(fast_src, fast_dst) == 0) {
        ctx->done_files += (exp_files > 0 ? exp_files : 1);
        ctx->done_bytes += exp_bytes;
        return 0;
    }
    const char *bname = strrchr(fast_dst, '/');
    bname = bname ? bname + 1 : fast_dst;
    if (rename(fast_src, fast_dst) == 0) {
        ctx->done_files += (exp_files > 0 ? exp_files : 1);
        ctx->done_bytes += exp_bytes;
        report_copy_progress(ctx, bname, false);
        return 0;
    }
    if (errno != EXDEV) return -1;
    if (copy_recursive(fast_src, fast_dst, ctx) != 0) return -1;
    if (g_cancelled) {
        errno = ECANCELED;
        return -1;
    }
    DeleteContext dctx = {0};
    return delete_recursive(fast_src, &dctx);
}

static int do_move_single(const char *src, const char *dst) {
    CopyContext ctx = {0};
    uint64_t t0 = current_time_ms();
    printf("MPIO_PID %ld\n", (long)getpid());
    report_copy_progress(&ctx, src, true);
    int result = move_single_item(src, dst, 1ULL, 0ULL, &ctx);
    int saved_errno = errno;
    report_copy_progress(&ctx, "", true);
    uint64_t elapsed = current_time_ms() - t0;
    if (g_cancelled) {
        printf("CANCELLED done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    if (result != 0) {
        fprintf(stderr, "Move failed from %s to %s: %s\n", src, dst, strerror(saved_errno));
        printf("COPY_ERROR errno=%d done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               saved_errno, ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    printf("COPY_DONE done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
           ctx.done_files, ctx.done_bytes, elapsed);
    fflush(stdout);
    return 0;
}

static int read_file_nul_tokens(FILE *list, char ***out_tokens, size_t *out_count) {
    char **tokens = NULL;
    char *line = NULL;
    size_t cap = 0;
    size_t count = 0;
    ssize_t len;
    while ((len = getdelim(&line, &cap, '\0', list)) != -1) {
        if (len <= 0 || line[len - 1] != '\0' || count >= INT32_MAX) {
            free(line);
            for (size_t i = 0; i < count; i++) free(tokens[i]);
            free(tokens);
            errno = EINVAL;
            return -1;
        }
        char **grown = realloc(tokens, (count + 1) * sizeof(char *));
        if (!grown) {
            free(line);
            for (size_t i = 0; i < count; i++) free(tokens[i]);
            free(tokens);
            errno = ENOMEM;
            return -1;
        }
        tokens = grown;
        tokens[count] = strdup(line);
        if (!tokens[count]) {
            free(line);
            for (size_t i = 0; i < count; i++) free(tokens[i]);
            free(tokens);
            errno = ENOMEM;
            return -1;
        }
        count++;
    }
    free(line);
    if (ferror(list)) {
        for (size_t i = 0; i < count; i++) free(tokens[i]);
        free(tokens);
        errno = EIO;
        return -1;
    }
    *out_tokens = tokens;
    *out_count = count;
    return 0;
}

static int do_copy_list(const char *list_path) {
    FILE *list = fopen(list_path, "rb");
    if (!list) return 1;
    char **tokens = NULL;
    size_t count = 0;
    int read_rc = read_file_nul_tokens(list, &tokens, &count);
    fclose(list);
    if (read_rc != 0 || count == 0 || (count % 2) != 0) {
        for (size_t i = 0; i < count; i++) free(tokens[i]);
        free(tokens);
        return 1;
    }

    CopyContext ctx = {0};
    ctx.is_recursive_batch = (count > 2);
    uint64_t t0 = current_time_ms();
    printf("MPIO_PID %ld\n", (long)getpid());
    report_copy_progress(&ctx, tokens[0], true);
    int result = 0;
    int saved_errno = 0;
    char fast_src[4096], fast_dst[4096];
    for (size_t i = 0; i < count; i += 2) {
        if (g_cancelled) { errno = ECANCELED; saved_errno = ECANCELED; result = -1; break; }
        if (prepare_copy_pair(tokens[i], tokens[i + 1], fast_src, sizeof(fast_src),
                              fast_dst, sizeof(fast_dst), &ctx) != 0
                || copy_recursive(fast_src, fast_dst, &ctx) != 0) {
            saved_errno = errno;
            result = -1;
            break;
        }
    }
    report_copy_progress(&ctx, "", true);
    uint64_t elapsed = current_time_ms() - t0;
    for (size_t i = 0; i < count; i++) free(tokens[i]);
    free(tokens);

    if (g_cancelled) {
        printf("CANCELLED done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    if (result != 0) {
        printf("COPY_ERROR errno=%d done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               saved_errno, ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    printf("COPY_DONE done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
           ctx.done_files, ctx.done_bytes, elapsed);
    fflush(stdout);
    return 0;
}

static uint64_t parse_u64_default(const char *s, uint64_t def_val);

static int do_move_list(const char *list_path) {
    FILE *list = fopen(list_path, "rb");
    if (!list) return 1;
    char **tokens = NULL;
    size_t count = 0;
    int read_rc = read_file_nul_tokens(list, &tokens, &count);
    fclose(list);
    if (read_rc != 0 || count == 0 || (count % 4) != 0) {
        for (size_t i = 0; i < count; i++) free(tokens[i]);
        free(tokens);
        return 1;
    }

    CopyContext ctx = {0};
    ctx.is_recursive_batch = (count > 4);
    uint64_t t0 = current_time_ms();
    printf("MPIO_PID %ld\n", (long)getpid());
    report_copy_progress(&ctx, tokens[0], true);
    int result = 0;
    int saved_errno = 0;
    for (size_t i = 0; i < count; i += 4) {
        if (g_cancelled) { errno = ECANCELED; saved_errno = ECANCELED; result = -1; break; }
        uint64_t exp_files = parse_u64_default(tokens[i + 2], 1ULL);
        uint64_t exp_bytes = parse_u64_default(tokens[i + 3], 0ULL);
        if (move_single_item(tokens[i], tokens[i + 1], exp_files, exp_bytes, &ctx) != 0) {
            saved_errno = errno;
            result = -1;
            break;
        }
    }
    report_copy_progress(&ctx, "", true);
    uint64_t elapsed = current_time_ms() - t0;
    for (size_t i = 0; i < count; i++) free(tokens[i]);
    free(tokens);

    if (g_cancelled) {
        printf("CANCELLED done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    if (result != 0) {
        printf("COPY_ERROR errno=%d done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
               saved_errno, ctx.done_files, ctx.done_bytes, elapsed);
        fflush(stdout);
        return 1;
    }
    printf("COPY_DONE done_files=%" PRIu64 " done_bytes=%" PRIu64 " ms=%" PRIu64 "\n",
           ctx.done_files, ctx.done_bytes, elapsed);
    fflush(stdout);
    return 0;
}

static int do_delete(int count, char *paths[]) {
    DeleteContext ctx = {0};
    uint64_t t0 = current_time_ms();
    printf("MPIO_PID %ld\n", (long)getpid());
    report_delete_progress(&ctx, "", true);
    int result = 0;
    int first_errno = 0;
    for (int i = 0; i < count; i++) {
        if (g_cancelled) { result = -1; first_errno = ECANCELED; break; }
        char fast_path[4096];
        if (resolve_fast_path(paths[i], fast_path, sizeof(fast_path)) != 0) {
            if (result == 0) first_errno = errno;
            result = -1;
            continue;
        }
        if (strcmp(fast_path, "/") == 0) {
            if (result == 0) first_errno = EPERM;
            result = -1;
            continue;
        }
        if (delete_recursive(fast_path, &ctx) != 0) {
            if (result == 0) first_errno = errno;
            result = -1;
            if (g_cancelled) break;
        }
    }
    report_delete_progress(&ctx, "", true);
    uint64_t elapsed = current_time_ms() - t0;

    if (g_cancelled) {
        printf("CANCELLED done_items=%" PRIu64 " ms=%" PRIu64 "\n", ctx.done_items, elapsed);
        fflush(stdout);
        return 1;
    }
    if (result != 0) {
        printf("DELETE_ERROR errno=%d done_items=%" PRIu64 " ms=%" PRIu64 "\n", first_errno, ctx.done_items, elapsed);
        fflush(stdout);
        return 1;
    }
    printf("DELETE_DONE done_items=%" PRIu64 " ms=%" PRIu64 "\n", ctx.done_items, elapsed);
    fflush(stdout);
    return 0;
}

static int64_t stat_mtime_ms(const struct stat *st) {
    int64_t ms = (int64_t)st->st_mtim.tv_sec * 1000LL
               + (int64_t)(st->st_mtim.tv_nsec / 1000000LL);
    return ms < 0 ? 0 : ms;
}

static DIR *open_target_dir(const char *raw_path, int *out_errno) {
    char fast_path[4096];
    DIR *dir = NULL;
    if (resolve_fast_path(raw_path, fast_path, sizeof(fast_path)) == 0) {
        dir = opendir(fast_path);
        if (dir) return dir;
        *out_errno = errno;
        if (strcmp(fast_path, raw_path) == 0) return NULL;
    } else {
        *out_errno = errno;
    }
    dir = opendir(raw_path);
    if (!dir) *out_errno = errno;
    return dir;
}

static int lstat_target_path(const char *raw_path, char *chosen_path, size_t chosen_cap,
                             struct stat *lst, int *out_errno) {
    if (resolve_fast_path(raw_path, chosen_path, chosen_cap) == 0) {
        if (lstat(chosen_path, lst) == 0) return 0;
        *out_errno = errno;
        if (strcmp(chosen_path, raw_path) == 0) return -1;
    } else {
        *out_errno = errno;
    }
    if (snprintf(chosen_path, chosen_cap, "%s", raw_path) >= (int)chosen_cap) {
        *out_errno = ENAMETOOLONG;
        return -1;
    }
    if (lstat(chosen_path, lst) == 0) return 0;
    *out_errno = errno;
    return -1;
}

static void write_nul_str(const char *s) {
    size_t len = strlen(s);
    if (len > 0) fwrite(s, 1, len, stdout);
    putchar('\0');
}

static void emit_err_code(int err) {
    char buf[32];
    snprintf(buf, sizeof(buf), "%d", err);
    write_nul_str("ERR");
    write_nul_str(buf);
}

static int emit_list_dir(const char *raw_path) {
    if (!raw_path || raw_path[0] == '\0') {
        emit_err_code(EINVAL);
        return 1;
    }
    int open_err = 0;
    DIR *dir = open_target_dir(raw_path, &open_err);
    if (!dir) {
        emit_err_code(open_err);
        return 1;
    }

    int dfd = dirfd(dir);
    size_t count = 0;
    int read_err = 0;
    for (;;) {
        errno = 0;
        struct dirent *entry = readdir(dir);
        if (!entry) {
            if (errno != 0) read_err = errno;
            break;
        }
        if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;

        struct stat lst;
        bool is_dir = false;
        bool is_file = false;
        bool is_link = false;
        uint64_t size = 0;
        int64_t mtime_ms = 0;
        char mode_str[16] = "-";

        if (dfd >= 0 && fstatat(dfd, entry->d_name, &lst, AT_SYMLINK_NOFOLLOW) == 0) {
            is_link = S_ISLNK(lst.st_mode);
            if (!is_link && !S_ISDIR(lst.st_mode) && !S_ISREG(lst.st_mode)) {
                continue;
            }
            if (is_link) {
                struct stat st;
                if (fstatat(dfd, entry->d_name, &st, 0) == 0) {
                    is_dir = S_ISDIR(st.st_mode);
                    is_file = !is_dir;
                    size = (!is_dir && S_ISREG(st.st_mode)) ? (uint64_t)st.st_size : 0ULL;
                    mtime_ms = stat_mtime_ms(&st);
                    snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(st.st_mode & 07777));
                } else {
                    is_dir = false;
                    is_file = true;
                    size = 0ULL;
                    mtime_ms = stat_mtime_ms(&lst);
                    snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(lst.st_mode & 07777));
                }
            } else {
                is_dir = S_ISDIR(lst.st_mode);
                is_file = S_ISREG(lst.st_mode);
                size = is_dir ? 0ULL : (uint64_t)lst.st_size;
                mtime_ms = stat_mtime_ms(&lst);
                snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(lst.st_mode & 07777));
            }
        } else {
            if (entry->d_type == DT_DIR) {
                is_dir = true;
            } else if (entry->d_type == DT_LNK) {
                is_link = true;
                is_file = true;
            } else if (entry->d_type == DT_REG || entry->d_type == DT_UNKNOWN) {
                is_file = true;
            } else {
                continue;
            }
        }

        printf("E %d %d %d %" PRIu64 " %" PRId64 " %s",
               is_dir ? 1 : 0, is_file ? 1 : 0, is_link ? 1 : 0,
               size, mtime_ms, mode_str);
        putchar('\0');
        write_nul_str(entry->d_name);
        count++;
    }
    closedir(dir);

    if (read_err != 0 && count == 0) {
        emit_err_code(read_err);
        return 1;
    }
    write_nul_str("OK");
    return 0;
}

static int emit_stat_path(const char *raw_path) {
    if (!raw_path || raw_path[0] == '\0') {
        emit_err_code(EINVAL);
        return 1;
    }
    char target[4096];
    struct stat lst;
    int err = 0;
    if (lstat_target_path(raw_path, target, sizeof(target), &lst, &err) != 0) {
        emit_err_code(err);
        return 1;
    }

    bool is_link = S_ISLNK(lst.st_mode);
    bool is_dir = false;
    bool is_file = false;
    uint64_t size = 0;
    int64_t mtime_ms = 0;
    char mode_str[16];

    if (is_link) {
        struct stat st;
        if (stat(target, &st) == 0) {
            is_dir = S_ISDIR(st.st_mode);
            is_file = !is_dir && (S_ISREG(st.st_mode) || !S_ISFIFO(st.st_mode));
            size = (!is_dir && S_ISREG(st.st_mode)) ? (uint64_t)st.st_size : 0ULL;
            mtime_ms = stat_mtime_ms(&st);
            snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(st.st_mode & 07777));
        } else {
            is_dir = false;
            is_file = true;
            size = 0ULL;
            mtime_ms = stat_mtime_ms(&lst);
            snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(lst.st_mode & 07777));
        }
    } else {
        is_dir = S_ISDIR(lst.st_mode);
        is_file = S_ISREG(lst.st_mode);
        size = is_dir ? 0ULL : (is_file ? (uint64_t)lst.st_size : 0ULL);
        mtime_ms = stat_mtime_ms(&lst);
        snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(lst.st_mode & 07777));
    }

    printf("S 1 %d %d %d %" PRIu64 " %" PRId64 " %s",
           is_dir ? 1 : 0, is_file ? 1 : 0, is_link ? 1 : 0,
           size, mtime_ms, mode_str);
    putchar('\0');
    return 0;
}

static bool virtual_root_name(const char *name) {
    static const char *names[] = {
        "proc", "sys", "dev", "acct", "config", "d", "linkerconfig", "data_mirror"
    };
    for (size_t i = 0; i < sizeof(names) / sizeof(names[0]); i++) {
        if (strcmp(name, names[i]) == 0) return true;
    }
    return false;
}

static bool virtual_mnt_name(const char *name) {
    static const char *names[] = {
        "runtime", "androidwritable", "installer", "pass_through", "user"
    };
    for (size_t i = 0; i < sizeof(names) / sizeof(names[0]); i++) {
        if (strcmp(name, names[i]) == 0) return true;
    }
    return false;
}

static int normalize_clean_path(const char *in, char *out, size_t cap) {
    if (!in || in[0] == '\0') {
        errno = EINVAL;
        return -1;
    }
    size_t len = strlen(in);
    while (len > 1 && in[len - 1] == '/') len--;
    if (len >= cap) {
        errno = ENAMETOOLONG;
        return -1;
    }
    memcpy(out, in, len);
    out[len] = '\0';
    return 0;
}

static bool scan_deadline_reached(uint64_t deadline_ms, uint64_t *ticks, bool *timed_out) {
    if (*timed_out) return true;
    if (deadline_ms > 0 && (((++(*ticks)) & 255ULL) == 0ULL)) {
        if (current_time_ms() >= deadline_ms) {
            *timed_out = true;
            return true;
        }
    }
    return false;
}

// root_kind: 0=normal, 1="/", 2="/mnt". Takes ownership of dfd and closes it before returning.
static void scan_fd_recursive(int dfd, int root_kind, int depth, ScanStats *stats,
                              uint64_t deadline_ms, uint64_t *ticks, bool *timed_out) {
    DIR *dir = fdopendir(dfd);
    if (!dir) {
        close(dfd);
        stats->errors++;
        return;
    }
    int cur_fd = dirfd(dir);
    for (;;) {
        if (g_cancelled || scan_deadline_reached(deadline_ms, ticks, timed_out)) break;
        errno = 0;
        struct dirent *entry = readdir(dir);
        if (!entry) {
            if (errno != 0) stats->errors++;
            break;
        }
        const char *name = entry->d_name;
        if (name[0] == '.' && (name[1] == '\0' || (name[1] == '.' && name[2] == '\0'))) {
            continue;
        }
        if (name[0] == '.') stats->hidden++;

        unsigned char dtype = entry->d_type;
        if ((root_kind == 1 && virtual_root_name(name))
                || (root_kind == 2 && virtual_mnt_name(name))) {
            if (dtype == DT_DIR) {
                stats->dirs++;
            } else if (dtype == DT_UNKNOWN) {
                struct stat vst;
                if (fstatat(cur_fd, name, &vst, AT_SYMLINK_NOFOLLOW) == 0 && S_ISDIR(vst.st_mode)) {
                    stats->dirs++;
                } else {
                    stats->files++;
                }
            } else {
                stats->files++;
            }
            continue;
        }

        if (dtype == DT_LNK || dtype == DT_FIFO || dtype == DT_CHR || dtype == DT_BLK || dtype == DT_SOCK) {
            stats->files++;
            continue;
        }

        int sub_kind = (root_kind == 1 && strcmp(name, "mnt") == 0) ? 2 : 0;

        if (dtype == DT_DIR) {
            stats->dirs++;
            if (depth >= 96) {
                stats->errors++;
                continue;
            }
            int subfd = openat(cur_fd, name, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
            if (subfd >= 0) {
                scan_fd_recursive(subfd, sub_kind, depth + 1, stats, deadline_ms, ticks, timed_out);
            } else {
                stats->errors++;
            }
            continue;
        }

        struct stat st;
        if (dtype == DT_REG) {
            if (fstatat(cur_fd, name, &st, AT_SYMLINK_NOFOLLOW) == 0 && S_ISREG(st.st_mode)) {
                stats->files++;
                stats->bytes += (uint64_t)st.st_size;
            } else {
                stats->errors++;
            }
            continue;
        }

        // DT_UNKNOWN fallback via fstatat relative to directory fd
        if (fstatat(cur_fd, name, &st, AT_SYMLINK_NOFOLLOW) != 0) {
            stats->errors++;
        } else if (S_ISDIR(st.st_mode)) {
            stats->dirs++;
            if (depth >= 96) {
                stats->errors++;
            } else {
                int subfd = openat(cur_fd, name, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
                if (subfd >= 0) {
                    scan_fd_recursive(subfd, sub_kind, depth + 1, stats, deadline_ms, ticks, timed_out);
                } else {
                    stats->errors++;
                }
            }
        } else if (S_ISREG(st.st_mode)) {
            stats->files++;
            stats->bytes += (uint64_t)st.st_size;
        } else {
            stats->files++;
        }
    }
    if (closedir(dir) != 0) stats->errors++;
}

static int measure_target_path(const char *raw_path, uint64_t timeout_ms,
                               ScanStats *out_stats, bool *out_timed_out, int *out_errno) {
    memset(out_stats, 0, sizeof(*out_stats));
    *out_timed_out = false;
    *out_errno = 0;

    char clean_path[4096];
    if (normalize_clean_path(raw_path, clean_path, sizeof(clean_path)) != 0) {
        *out_errno = errno;
        return -1;
    }

    char target[4096];
    struct stat lst;
    int err = 0;
    if (lstat_target_path(clean_path, target, sizeof(target), &lst, &err) != 0) {
        *out_errno = err;
        return -1;
    }

    bool target_is_dir = S_ISDIR(lst.st_mode);
    bool target_is_link = S_ISLNK(lst.st_mode);
    if (target_is_link) {
        struct stat st;
        if (stat(target, &st) == 0 && S_ISDIR(st.st_mode)) {
            target_is_dir = true;
            char real_target[4096];
            if (realpath(target, real_target) != NULL && virtual_filesystem(real_target)) {
                out_stats->dirs = 1;
                return 0;
            }
        }
    }

    if (target_is_dir) {
        out_stats->dirs = 1;
        if (virtual_filesystem(clean_path) || virtual_filesystem(target)) {
            return 0;
        }
        int open_flags = O_RDONLY | O_DIRECTORY | O_CLOEXEC;
        if (!target_is_link) {
            open_flags |= O_NOFOLLOW;
        }
        int root_fd = open(target, open_flags);
        if (root_fd < 0) {
            *out_errno = errno;
            return -1;
        }
        int root_kind = (strcmp(target, "/") == 0) ? 1 : (strcmp(target, "/mnt") == 0 ? 2 : 0);
        uint64_t deadline_ms = (timeout_ms > 0) ? (current_time_ms() + timeout_ms) : 0ULL;
        uint64_t ticks = 0ULL;
        scan_fd_recursive(root_fd, root_kind, 0, out_stats, deadline_ms, &ticks, out_timed_out);
        return 0;
    }

    out_stats->files = 1;
    if (S_ISREG(lst.st_mode)) {
        out_stats->bytes = (uint64_t)lst.st_size;
    }
    return 0;
}

// Reads a single NUL-terminated token. Returns 1 on success, 0 on clean EOF, -1 if oversized.
static int read_nul_token(char *buf, size_t cap) {
    size_t len = 0;
    for (;;) {
        int ch = getchar();
        if (ch == EOF) return 0;
        if (ch == '\0') {
            buf[len] = '\0';
            return 1;
        }
        if (len + 1 < cap) {
            buf[len++] = (char)ch;
        } else {
            // Drain the remainder of the oversized token so stream stays synchronized.
            while ((ch = getchar()) != EOF && ch != '\0') {}
            return ch == EOF ? 0 : -1;
        }
    }
}

static uint64_t parse_u64_default(const char *s, uint64_t def_val) {
    if (!s || s[0] == '\0') return def_val;
    char *end = NULL;
    unsigned long long v = strtoull(s, &end, 10);
    if (end == s || *end != '\0') return def_val;
    return (uint64_t)v;
}

static int handle_serve_dirsize(char *path, size_t path_cap) {
    char num_buf[64];
    int r_t = read_nul_token(num_buf, sizeof(num_buf));
    if (r_t == 0) return 0;
    int r_p = read_nul_token(path, path_cap);
    if (r_p == 0) return 0;
    if (r_t < 0) {
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }
    if (r_p < 0) {
        emit_err_code(ENAMETOOLONG);
        fflush(stdout);
        return 1;
    }
    uint64_t timeout_ms = parse_u64_default(num_buf, 3000ULL);
    ScanStats st;
    bool timed_out = false;
    int err = 0;
    if (measure_target_path(path, timeout_ms, &st, &timed_out, &err) != 0) {
        emit_err_code(err);
    } else {
        printf("D %d %" PRIu64 " %" PRIu64 " %" PRIu64 " %" PRIu64 " %" PRIu64,
               timed_out ? 1 : 0, st.bytes, st.files, st.dirs, st.hidden, st.errors);
        putchar('\0');
    }
    fflush(stdout);
    return 1;
}

static int handle_serve_batch_dirsize(char *path, size_t path_cap) {
    char per_buf[64], total_buf[64], count_buf[64];
    int r_per = read_nul_token(per_buf, sizeof(per_buf));
    if (r_per == 0) return 0;
    int r_tot = read_nul_token(total_buf, sizeof(total_buf));
    if (r_tot == 0) return 0;
    int r_cnt = read_nul_token(count_buf, sizeof(count_buf));
    if (r_cnt == 0) return 0;

    if (r_per < 0 || r_tot < 0 || r_cnt < 0) {
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }
    uint64_t per_ms = parse_u64_default(per_buf, 1200ULL);
    uint64_t total_ms = parse_u64_default(total_buf, 4000ULL);
    uint64_t count = parse_u64_default(count_buf, 0ULL);
    if (count > 100000ULL) {
        // Drain tokens would be huge; reject invalid batch size clearly.
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }

    uint64_t total_deadline = (total_ms > 0ULL) ? (current_time_ms() + total_ms) : 0ULL;
    for (uint64_t i = 0ULL; i < count; i++) {
        int r_p = read_nul_token(path, path_cap);
        if (r_p == 0) return 0;
        if (r_p < 0) {
            printf("I %" PRIu64 " 0 0 0 0 0 1", i);
            putchar('\0');
            continue;
        }
        uint64_t effective_ms = per_ms;
        if (total_deadline > 0ULL) {
            uint64_t now = current_time_ms();
            if (now >= total_deadline) {
                printf("I %" PRIu64 " 1 0 0 0 0 0", i);
                putchar('\0');
                continue;
            }
            uint64_t rem = total_deadline - now;
            if (effective_ms == 0ULL || rem < effective_ms) {
                effective_ms = rem;
            }
        }
        ScanStats st;
        bool timed_out = false;
        int err = 0;
        if (measure_target_path(path, effective_ms, &st, &timed_out, &err) != 0) {
            printf("I %" PRIu64 " 0 0 0 0 0 1", i);
        } else {
            printf("I %" PRIu64 " %d %" PRIu64 " %" PRIu64 " %" PRIu64 " %" PRIu64 " %" PRIu64,
                   i, timed_out ? 1 : 0, st.bytes, st.files, st.dirs, st.hidden, st.errors);
        }
        putchar('\0');
    }
    write_nul_str("OK");
    fflush(stdout);
    return 1;
}

static int do_serve(void) {
    static char out_buf[65536];
    setvbuf(stdout, out_buf, _IOFBF, sizeof(out_buf));
    printf("MPIO_SERVE 2\n");
    fflush(stdout);

    char op[16];
    char path[4096];
    for (;;) {
        int r_op = read_nul_token(op, sizeof(op));
        if (r_op == 0) break;
        if (r_op < 0) {
            emit_err_code(EINVAL);
            fflush(stdout);
            continue;
        }
        if (strcmp(op, "Q") == 0) {
            write_nul_str("BYE");
            fflush(stdout);
            return 0;
        }
        if (strcmp(op, "L") == 0 || strcmp(op, "S") == 0) {
            int r_path = read_nul_token(path, sizeof(path));
            if (r_path == 0) break;
            if (r_path < 0) {
                emit_err_code(ENAMETOOLONG);
            } else if (op[0] == 'L') {
                emit_list_dir(path);
            } else {
                emit_stat_path(path);
            }
            fflush(stdout);
            continue;
        }
        if (strcmp(op, "D") == 0) {
            if (!handle_serve_dirsize(path, sizeof(path))) break;
            continue;
        }
        if (strcmp(op, "B") == 0) {
            if (!handle_serve_batch_dirsize(path, sizeof(path))) break;
            continue;
        }
        emit_err_code(EINVAL);
        fflush(stdout);
    }
    return 0;
}

// A NUL-delimited list avoids Android's per-argument limit for large selections
// and preserves spaces, quotes and newlines without invoking a shell per file.
static int from_path_list(const char *command, const char *list_path) {
    FILE *list = fopen(list_path, "rb");
    if (!list) return 1;
    char **paths = NULL, *line = NULL;
    size_t capacity = 0, count = 0;
    ssize_t len;
    int result = 1;
    while ((len = getdelim(&line, &capacity, '\0', list)) != -1) {
        if (len <= 1 || line[len - 1] != '\0' || count >= INT32_MAX) goto done;
        char **grown = realloc(paths, (count + 1) * sizeof(char *));
        if (!grown) goto done;
        paths = grown;
        paths[count] = strdup(line);
        if (!paths[count]) goto done;
        count++;
    }
    if (!ferror(list) && count > 0) {
        result = strcmp(command, "scan") == 0 ? do_scan((int)count, paths) : do_delete((int)count, paths);
    }
done:
    free(line);
    for (size_t i = 0; i < count; i++) free(paths[i]);
    free(paths);
    fclose(list);
    return result;
}

int main(int argc, char *argv[]) {
    signal(SIGINT, sig_handler);
    signal(SIGTERM, sig_handler);
    signal(SIGPIPE, SIG_IGN);
    signal(SIGXFSZ, SIG_IGN); // Surface EFBIG as a copy error instead of dying mid-file.

    if (argc < 2) {
        fprintf(stderr, "MPIO v1.2 Native I/O Daemon for MP-Manager\n");
        fprintf(stderr, "Usage:\n");
        fprintf(stderr, "  %s serve\n", argv[0]);
        fprintf(stderr, "  %s list <dir>\n", argv[0]);
        fprintf(stderr, "  %s stat <path>\n", argv[0]);
        fprintf(stderr, "  %s scan <path1> [path2 ...] | --list <file>\n", argv[0]);
        fprintf(stderr, "  %s copy <src> <dst> | --list <file>\n", argv[0]);
        fprintf(stderr, "  %s move <src> <dst> | --list <file>\n", argv[0]);
        fprintf(stderr, "  %s delete <path1> [path2 ...] | --list <file>\n", argv[0]);
        return 1;
    }

    const char *cmd = argv[1];
    if (strcmp(cmd, "serve") == 0) {
        return do_serve();
    } else if (strcmp(cmd, "list") == 0) {
        if (argc < 3) return 1;
        int rc = emit_list_dir(argv[2]);
        fflush(stdout);
        return rc;
    } else if (strcmp(cmd, "stat") == 0) {
        if (argc < 3) return 1;
        int rc = emit_stat_path(argv[2]);
        fflush(stdout);
        return rc;
    }
    if (argc == 4 && strcmp(argv[2], "--list") == 0) {
        if (strcmp(cmd, "scan") == 0 || strcmp(cmd, "delete") == 0) {
            return from_path_list(cmd, argv[3]);
        } else if (strcmp(cmd, "copy") == 0) {
            return do_copy_list(argv[3]);
        } else if (strcmp(cmd, "move") == 0) {
            return do_move_list(argv[3]);
        }
    }
    if (strcmp(cmd, "scan") == 0) {
        if (argc < 3) return 1;
        return do_scan(argc - 2, argv + 2);
    } else if (strcmp(cmd, "copy") == 0) {
        if (argc < 4) return 1;
        return do_copy(argv[2], argv[3]);
    } else if (strcmp(cmd, "move") == 0) {
        if (argc < 4) return 1;
        return do_move_single(argv[2], argv[3]);
    } else if (strcmp(cmd, "delete") == 0) {
        if (argc < 3) return 1;
        return do_delete(argc - 2, argv + 2);
    } else {
        fprintf(stderr, "Unknown command: %s\n", cmd);
        return 1;
    }
}
