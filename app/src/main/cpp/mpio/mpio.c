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
#include <sys/vfs.h>
#include <sys/sendfile.h>
#include <sys/xattr.h>
#include <sys/syscall.h>
#include <sys/types.h>
#include <sys/time.h>
#include <time.h>
#include <utime.h>
#include <errno.h>
#include <signal.h>
#include <pthread.h>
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

#ifndef FUSE_SUPER_MAGIC
#define FUSE_SUPER_MAGIC 0x65735546ULL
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

static bool fd_is_fuse(int fd) {
    struct statfs sfs;
    return fstatfs(fd, &sfs) == 0 && (uint64_t)sfs.f_type == (uint64_t)FUSE_SUPER_MAGIC;
}

static bool path_is_fuse(const char *path) {
    struct statfs sfs;
    if (statfs(path, &sfs) == 0) {
        return (uint64_t)sfs.f_type == (uint64_t)FUSE_SUPER_MAGIC;
    }
    if (errno == ENOENT) {
        // Broken symlinks make statfs(path) return ENOENT; inspect parent instead.
        char parent[4096];
        int n = snprintf(parent, sizeof(parent), "%s", path);
        if (n > 0 && (size_t)n < sizeof(parent)) {
            char *slash = strrchr(parent, '/');
            if (!slash) {
                snprintf(parent, sizeof(parent), ".");
            } else if (slash == parent) {
                parent[1] = '\0';
            } else {
                *slash = '\0';
            }
            if (statfs(parent, &sfs) == 0) {
                return (uint64_t)sfs.f_type == (uint64_t)FUSE_SUPER_MAGIC;
            }
        }
    }
    return false;
}

static bool is_fuse_ignorable_perm_err(int err) {
    return err == EPERM || err == EACCES || err == EOPNOTSUPP
            || err == ENOSYS || err == EINVAL;
}

static bool is_fallback_stat_err(int err) {
    return err == ENOENT || err == ENOTDIR || err == EACCES;
}

static void write_sanitized(FILE *stream, const char *s) {
    if (!s) return;
    for (const char *p = s; *p; p++) {
        fputc(*p == '\n' || *p == '\r' ? ' ' : *p, stream);
    }
}

static void log_pair_error(const char *verb, const char *src, const char *dst,
                           const char *resolved_src, const char *resolved_dst,
                           const char *step, int err) {
    const char *safe_src = src ? src : "(null)";
    const char *safe_dst = dst ? dst : "(null)";
    fprintf(stderr, "%s failed from ", verb);
    write_sanitized(stderr, safe_src);
    fprintf(stderr, " to ");
    write_sanitized(stderr, safe_dst);
    if (resolved_src && resolved_dst
            && (strcmp(resolved_src, safe_src) != 0 || strcmp(resolved_dst, safe_dst) != 0)) {
        fprintf(stderr, " (resolved ");
        write_sanitized(stderr, resolved_src);
        fprintf(stderr, " -> ");
        write_sanitized(stderr, resolved_dst);
        fputc(')', stderr);
    }
    fprintf(stderr, " [%s]: %s\n", step ? step : "unknown", strerror(err));
}

static void log_path_error(const char *verb, const char *path, int err) {
    fprintf(stderr, "%s failed for ", verb);
    write_sanitized(stderr, path);
    fprintf(stderr, ": %s\n", strerror(err));
}

static int apply_shared_owner_mode_fd(int dfd, uid_t uid, gid_t gid, mode_t mode, bool is_fuse) {
    if (fchown(dfd, uid, gid) != 0) {
        int err = errno;
        if (!(is_fuse && is_fuse_ignorable_perm_err(err))) {
            errno = err;
            return -1;
        }
    }
    if (fchmod(dfd, mode) != 0) {
        int err = errno;
        if (!(is_fuse && is_fuse_ignorable_perm_err(err))) {
            errno = err;
            return -1;
        }
    }
    return 0;
}

static int apply_shared_owner_mode_path(const char *path, uid_t uid, gid_t gid, mode_t mode) {
    if (chown(path, uid, gid) != 0) {
        int err = errno;
        if (!(is_fuse_ignorable_perm_err(err) && path_is_fuse(path))) {
            errno = err;
            return -1;
        }
    }
    if (chmod(path, mode) != 0) {
        int err = errno;
        if (!(is_fuse_ignorable_perm_err(err) && path_is_fuse(path))) {
            errno = err;
            return -1;
        }
    }
    return 0;
}

static int strip_trailing_slashes(const char *in, char *out, size_t out_size) {
    if (!in || in[0] == '\0') {
        errno = EINVAL;
        return -1;
    }
    size_t len = strlen(in);
    while (len > 1 && in[len - 1] == '/') len--;
    if (len >= out_size) {
        errno = ENAMETOOLONG;
        return -1;
    }
    memcpy(out, in, len);
    out[len] = '\0';
    return 0;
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
    // Strip trailing slashes before splitting parent/name so realpath never
    // follows the final symlink (recursive copies preserve symlinks).
    char clean[4096];
    char parent[4096];
    char real_parent[4096];
    char resolved[4096];
    if (strip_trailing_slashes(in, clean, sizeof(clean)) != 0) {
        return -1;
    }
    in = clean;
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

// Fall back to /storage/emulated/<user> only when /data/media/<user> is missing
// or inaccessible in this mount namespace while the FUSE view exists.
static bool fallback_missing_data_media_root(const char *fast_path, char *out, size_t out_cap) {
    if (geteuid() != 0 || strncmp(fast_path, "/data/media/", 12) != 0) return false;
    const char *uid_start = fast_path + 12;
    const char *rest = strchr(uid_start, '/');
    size_t uid_len = rest ? (size_t)(rest - uid_start) : strlen(uid_start);
    if (uid_len == 0 || uid_len >= 32) return false;
    char media_root[64];
    char emu_root[64];
    int mlen = snprintf(media_root, sizeof(media_root), "/data/media/%.*s", (int)uid_len, uid_start);
    int elen = snprintf(emu_root, sizeof(emu_root), "/storage/emulated/%.*s", (int)uid_len, uid_start);
    if (mlen < 0 || (size_t)mlen >= sizeof(media_root) || elen < 0 || (size_t)elen >= sizeof(emu_root)) {
        return false;
    }
    struct stat st;
    if (stat(media_root, &st) == 0) return false;
    if (!is_fallback_stat_err(errno)) return false;
    if (stat(emu_root, &st) != 0) return false;
    int len = snprintf(out, out_cap, "%s%s", emu_root, rest ? rest : "");
    return len >= 0 && (size_t)len < out_cap;
}

static int resolve_target_fast_path(const char *in, char *out, size_t out_size) {
    if (resolve_fast_path(in, out, out_size) != 0) return -1;
    char emu_path[4096];
    if (fallback_missing_data_media_root(out, emu_path, sizeof(emu_path))) {
        int len = snprintf(out, out_size, "%s", emu_path);
        if (len < 0 || (size_t)len >= out_size) {
            errno = ENAMETOOLONG;
            return -1;
        }
    }
    return 0;
}

static int lstat_target_path(const char *raw_path, char *chosen_path, size_t chosen_cap,
                             struct stat *lst, int *out_errno);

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
        struct stat target_st;
        int stat_err = 0;
        if (lstat_target_path(paths[i], fast_path, sizeof(fast_path), &target_st, &stat_err) != 0) {
            if (stat_err == ENAMETOOLONG || stat_err == EINVAL) return 1;
            if (resolve_fast_path(paths[i], fast_path, sizeof(fast_path)) != 0) return 1;
        }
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
    write_sanitized(stdout, cur_name);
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
    uint64_t total_size = 0;
    struct stat dst_st = {0};
    dst_st.st_size = -1;
    const char *fail_step = "open_src";

    if (g_cancelled) {
        fail_step = "cancelled";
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

    // Use the opened source, not potentially stale path attributes.
    if (fstat(sfd, st) != 0) {
        fail_step = "fstat_src";
        goto fail;
    }
    if (!S_ISREG(st->st_mode) || st->st_size < 0) {
        fail_step = "invalid_src";
        errno = EINVAL;
        goto fail;
    }

    total_size = (uint64_t)st->st_size;
    bool large_file = (total_size >= SYNC_WINDOW_SIZE);
    mode_t mode = st->st_mode & 07777;
    // Do not truncate until we know this is a different regular file. A
    // hardlink or storage alias of the source must never destroy the source.
    dfd = open(dst, O_WRONLY | O_CREAT | O_CLOEXEC, mode | 0644);
    if (dfd < 0) {
        fail_step = "open_dst";
        goto fail;
    }
    if (fstat(dfd, &dst_st) != 0) {
        fail_step = "fstat_dst_open";
        goto fail;
    }
    if (!S_ISREG(dst_st.st_mode)
            || (st->st_dev == dst_st.st_dev && st->st_ino == dst_st.st_ino)) {
        fail_step = "same_inode_or_nonreg";
        errno = EINVAL;
        goto fail;
    }
    if (ftruncate(dfd, 0) != 0) {
        fail_step = "ftruncate";
        goto fail;
    }
    dst_modified = true;

    bool dst_is_fuse = fd_is_fuse(dfd);
    (void)posix_fadvise(sfd, 0, 0, POSIX_FADV_SEQUENTIAL);

    const char *bname = strrchr(dst, '/');
    bname = bname ? bname + 1 : dst;

#if !defined(read) && !defined(write)
    bool is_fuse = fd_is_fuse(sfd) || dst_is_fuse;
    // Bypass copy_file_range/sendfile on FUSE (Android 15 FUSE passthrough on Linux 6.6
    // can return EIO or stale backing inode attributes on zero-copy transfers).
    bool try_cfr = (total_size > 0) && !is_fuse;
    bool try_sendfile = (total_size > 0) && !is_fuse;
#endif
    bool sfr_ok = true;

    while (copied < total_size) {
        if (g_cancelled) {
            fail_step = "cancelled";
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
                        || errno == EOPNOTSUPP || errno == EPERM
                        || errno == EIO || errno == EACCES || errno == EBADF) {
                    try_cfr = false;
                    if (lseek(sfd, (off_t)copied, SEEK_SET) == (off_t)-1
                            || lseek(dfd, (off_t)copied, SEEK_SET) == (off_t)-1) {
                        fail_step = "lseek_after_cfr";
                        goto fail;
                    }
                } else {
                    fail_step = "copy_file_range";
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
                        || errno == ESPIPE || errno == EPERM
                        || errno == EIO || errno == EACCES || errno == EBADF) {
                    try_sendfile = false;
                    if (lseek(sfd, (off_t)copied, SEEK_SET) == (off_t)-1
                            || lseek(dfd, (off_t)copied, SEEK_SET) == (off_t)-1) {
                        fail_step = "lseek_after_sendfile";
                        goto fail;
                    }
                } else {
                    fail_step = "sendfile";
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
                fail_step = "read";
                goto fail;
            }
            if (n == 0) {
                // Unexpected early EOF while copied < total_size.
                break;
            }
            ssize_t written = 0;
            while (written < n) {
                if (g_cancelled) {
                    fail_step = "cancelled";
                    errno = ECANCELED;
                    goto fail;
                }
                ssize_t w = write(dfd, g_io_buffer + written, (size_t)(n - written));
                if (w < 0) {
                    if (errno == EINTR) continue;
                    fail_step = "write";
                    goto fail;
                }
                if (w == 0) {
                    fail_step = "zero_write";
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
                                fail_step = "sync_range";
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
                    fail_step = "sync_range";
                    goto fail;
                }
            }
            if (!sfr_ok) {
                if (flush_fd_interruptible(dfd, false) != 0) {
                    fail_step = "fdatasync_window";
                    goto fail;
                }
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
    if (fstat(sfd, &final_src) != 0 || fstat(dfd, &dst_st) != 0) {
        fail_step = "fstat_final";
        goto fail;
    }
    if (copied != total_size) {
        fail_step = "verify_copied";
        errno = EIO;
        goto fail;
    }
    if (final_src.st_size != st->st_size
            || final_src.st_mtim.tv_sec != st->st_mtim.tv_sec
            || final_src.st_mtim.tv_nsec != st->st_mtim.tv_nsec) {
        fail_step = "verify_src_modified";
        errno = EIO;
        goto fail;
    }
    if (dst_st.st_size != st->st_size) {
        // On Android 15 / Linux 6.6 FUSE passthrough, fstat() after ftruncate+write
        // can return a stale cached i_size until fdatasync refreshes the inode.
        if (flush_fd_interruptible(dfd, false) != 0) {
            fail_step = "fdatasync_verify";
            goto fail;
        }
        if (fstat(dfd, &dst_st) != 0) {
            fail_step = "fstat_dst_retry";
            goto fail;
        }
        if (dst_st.st_size != st->st_size) {
            fail_step = "verify_dst_size";
            errno = EIO;
            goto fail;
        }
    }

    if (apply_times_fd(dfd, dst, st) != 0) {
        fail_step = "futimens";
        goto fail;
    }

    if (ctx->is_shared_storage && geteuid() == 0) {
        if (apply_shared_owner_mode_fd(dfd, ctx->dst_uid, ctx->dst_gid, 0660, dst_is_fuse) != 0) {
            fail_step = "fchown_fchmod_shared";
            goto fail;
        }
    } else if (!dst_is_fuse) {
        if (fchmod(dfd, mode) != 0) {
            fail_step = "fchmod";
            goto fail;
        }
    } else if (fchmod(dfd, mode) != 0 && !is_fuse_ignorable_perm_err(errno)) {
        fail_step = "fchmod_fuse";
        goto fail;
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
        if (flush_fd_interruptible(dfd, true) != 0) {
            fail_step = "fsync";
            goto fail;
        }
        ctx->unsynced_small_bytes = 0;
        ctx->unsynced_small_files = 0;
    }
    if (large_file) {
        (void)posix_fadvise(dfd, 0, 0, POSIX_FADV_DONTNEED);
    }

    if (g_cancelled) {
        fail_step = "cancelled";
        errno = ECANCELED;
        goto fail;
    }
    int close_result = close(dfd);
    dfd = -1; // Linux closes the fd even when close reports an error; never retry.
    if (close_result != 0) {
        fail_step = "close_dst";
        goto fail;
    }
    close_result = close(sfd);
    sfd = -1;
    if (close_result != 0) {
        fail_step = "close_src";
        goto fail;
    }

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
        fprintf(stderr, "Copy failed from ");
        write_sanitized(stderr, src);
        fprintf(stderr, " to ");
        write_sanitized(stderr, dst);
        fprintf(stderr, " [%s copied=%" PRIu64 "/%" PRIu64 " dst_size=%" PRId64 "]: %s\n",
                fail_step, copied, total_size, (int64_t)dst_st.st_size, strerror(saved_errno));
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
            if (apply_shared_owner_mode_path(dst, ctx->dst_uid, ctx->dst_gid, 02770) != 0) return -1;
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
            if (apply_shared_owner_mode_path(dst, ctx->dst_uid, ctx->dst_gid, 02770) != 0) return -1;
        } else {
            if (chmod(dst, st.st_mode & 07777) != 0) {
                int err = errno;
                if (!(is_fuse_ignorable_perm_err(err) && path_is_fuse(dst))) {
                    errno = err;
                    return -1;
                }
            }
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
        if (ctx->is_shared_storage && geteuid() == 0 && lchown(dst, ctx->dst_uid, ctx->dst_gid) != 0) {
            int err = errno;
            if (!(is_fuse_ignorable_perm_err(err) && path_is_fuse(dst))) {
                errno = err;
                return -1;
            }
        }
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
    int n = snprintf(tmp, sizeof(tmp), "%s", dir_path);
    if (n < 0 || (size_t)n >= sizeof(tmp)) {
        errno = ENAMETOOLONG;
        return -1;
    }
    size_t len = (size_t)n;
    if (len == 0) return 0;
    while (len > 1 && tmp[len - 1] == '/') tmp[--len] = '\0';
    for (char *p = tmp + 1; *p; p++) {
        if (*p == '/') {
            *p = '\0';
            int result = mkdir(tmp, shared_root ? 02770 : 0755);
            if (result != 0 && errno != EEXIST) return -1;
            if (result == 0 && shared_root) {
                if (apply_shared_owner_mode_path(tmp, uid, gid, 02770) != 0) return -1;
            }
            *p = '/';
        }
    }
    int result = mkdir(tmp, shared_root ? 02770 : 0755);
    if (result != 0 && errno != EEXIST) return -1;
    if (result == 0 && shared_root) {
        if (apply_shared_owner_mode_path(tmp, uid, gid, 02770) != 0) return -1;
    }
    return 0;
}

static int prepare_copy_pair(const char *src, const char *dst,
                             char *fast_src, size_t fast_src_cap,
                             char *fast_dst, size_t fast_dst_cap,
                             CopyContext *ctx, const char **out_step) {
    if (out_step) *out_step = "validate_args";
    if (!src || !dst || src[0] == '\0' || dst[0] == '\0') {
        errno = EINVAL;
        return -1;
    }
    if (resolve_fast_path(src, fast_src, fast_src_cap) != 0) {
        if (out_step) *out_step = "resolve_src";
        return -1;
    }
    if (resolve_target_fast_path(dst, fast_dst, fast_dst_cap) != 0) {
        if (out_step) *out_step = "resolve_dst";
        return -1;
    }

    struct stat src_st;
    if (lstat(fast_src, &src_st) != 0) {
        int fast_err = errno;
        char raw_src[4096];
        if (is_fallback_stat_err(fast_err)
                && strip_trailing_slashes(src, raw_src, sizeof(raw_src)) == 0
                && strcmp(fast_src, raw_src) != 0
                && strlen(raw_src) < fast_src_cap
                && lstat(raw_src, &src_st) == 0) {
            snprintf(fast_src, fast_src_cap, "%s", raw_src);
        } else {
            errno = fast_err;
            if (out_step) *out_step = "lstat_src";
            return -1;
        }
    }

    if (strcmp(fast_dst, "/") == 0) {
        errno = EINVAL;
        if (out_step) *out_step = "invalid_dst";
        return -1;
    }

    // Reject directory copies/moves into themselves (also through symlink aliases).
    char real_src[4096];
    if (S_ISDIR(src_st.st_mode)) {
        if (!realpath(fast_src, real_src)) {
            if (out_step) *out_step = "realpath_src";
            return -1;
        }
        char ancestor[4096];
        char real_ancestor[4096];
        snprintf(ancestor, sizeof(ancestor), "%s", fast_dst);
        while (!realpath(ancestor, real_ancestor)) {
            if (errno != ENOENT) {
                if (out_step) *out_step = "realpath_dst";
                return -1;
            }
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
            if (out_step) *out_step = "self_copy";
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
        if (mkdir_p(dst_parent, ctx->dst_uid, ctx->dst_gid, ctx->is_shared_storage) != 0) {
            if (out_step) *out_step = "mkdir_dst_parent";
            return -1;
        }
    }
    return 0;
}

static int do_copy(const char *src, const char *dst) {
    char fast_src[4096] = "";
    char fast_dst[4096] = "";
    const char *fail_step = "prepare";
    CopyContext ctx = {0};
    uint64_t t0 = current_time_ms();
    int result = -1;
    printf("MPIO_PID %ld\n", (long)getpid());
    report_copy_progress(&ctx, src, true);
    if (prepare_copy_pair(src, dst, fast_src, sizeof(fast_src),
                          fast_dst, sizeof(fast_dst), &ctx, &fail_step) != 0) goto finished;

    fail_step = "copy_recursive";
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
        log_pair_error("Copy", src, dst, fast_src[0] ? fast_src : NULL,
                       fast_dst[0] ? fast_dst : NULL, fail_step, saved_errno);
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
    write_sanitized(stdout, cur_name);
    putchar('\n');
    fflush(stdout);
}

#define MPIO_DELETE_WORKERS 6

static void record_delete_progress(DeleteContext *ctx, pthread_mutex_t *lock,
                                   uint64_t delta, const char *cur_name, bool force) {
    if (lock) pthread_mutex_lock(lock);
    ctx->done_items += delta;
    report_delete_progress(ctx, cur_name, force);
    if (lock) pthread_mutex_unlock(lock);
}

typedef struct {
    char **items;
    size_t count;
    size_t cap;
} DeleteNameList;

static void delete_name_list_free(DeleteNameList *list) {
    if (!list) return;
    for (size_t i = 0; i < list->count; i++) {
        free(list->items[i]);
    }
    free(list->items);
    list->items = NULL;
    list->count = 0;
    list->cap = 0;
}

static int delete_name_list_push(DeleteNameList *list, const char *name) {
    if (list->count == list->cap) {
        size_t new_cap = list->cap ? list->cap * 2 : 32;
        char **grown = realloc(list->items, new_cap * sizeof(char *));
        if (!grown) return -1;
        list->items = grown;
        list->cap = new_cap;
    }
    char *copy = strdup(name);
    if (!copy) return -1;
    list->items[list->count++] = copy;
    return 0;
}

static int delete_dir_contents_fd(int dfd, DeleteContext *ctx, int depth,
                                  bool allow_parallel, pthread_mutex_t *progress_lock);

typedef struct {
    int dfd;
    DeleteContext *ctx;
    pthread_mutex_t *progress_lock;
    int depth;
    char **names;
    size_t count;
    size_t next_idx;
    pthread_mutex_t queue_lock;
    int first_errno;
} DeletePoolState;

static void delete_pool_record_error(DeletePoolState *pool, int err) {
    pthread_mutex_lock(&pool->queue_lock);
    if (pool->first_errno == 0) pool->first_errno = err ? err : EIO;
    pthread_mutex_unlock(&pool->queue_lock);
}

static bool delete_pool_next(DeletePoolState *pool, size_t *out_idx) {
    pthread_mutex_lock(&pool->queue_lock);
    if (g_cancelled) {
        if (pool->first_errno == 0) pool->first_errno = ECANCELED;
        pthread_mutex_unlock(&pool->queue_lock);
        return false;
    }
    if (pool->first_errno != 0 || pool->next_idx >= pool->count) {
        pthread_mutex_unlock(&pool->queue_lock);
        return false;
    }
    *out_idx = pool->next_idx++;
    pthread_mutex_unlock(&pool->queue_lock);
    return true;
}

static void *delete_leaf_worker(void *arg) {
    DeletePoolState *pool = (DeletePoolState *)arg;
    size_t idx = 0;
    uint64_t local_done = 0;
    const char *last_name = NULL;
    while (delete_pool_next(pool, &idx)) {
        const char *name = pool->names[idx];
        if (unlinkat(pool->dfd, name, 0) != 0) {
            if (errno == ENOENT) continue;
            if (errno == EISDIR) {
                int subfd = openat(pool->dfd, name, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
                if (subfd < 0) {
                    if (errno == ENOENT) continue;
                    delete_pool_record_error(pool, errno);
                    break;
                }
                if (delete_dir_contents_fd(subfd, pool->ctx, pool->depth + 1,
                                           false, pool->progress_lock) != 0) {
                    delete_pool_record_error(pool, errno);
                    break;
                }
                if (g_cancelled) {
                    delete_pool_record_error(pool, ECANCELED);
                    break;
                }
                if (unlinkat(pool->dfd, name, AT_REMOVEDIR) != 0 && errno != ENOENT) {
                    delete_pool_record_error(pool, errno);
                    break;
                }
            } else {
                delete_pool_record_error(pool, errno);
                break;
            }
        }
        local_done++;
        last_name = name;
        if (local_done >= 16) {
            record_delete_progress(pool->ctx, pool->progress_lock, local_done, last_name, false);
            local_done = 0;
        }
    }
    if (local_done > 0) {
        record_delete_progress(pool->ctx, pool->progress_lock, local_done, last_name, false);
    }
    return NULL;
}

static void *delete_dir_worker(void *arg) {
    DeletePoolState *pool = (DeletePoolState *)arg;
    size_t idx = 0;
    while (delete_pool_next(pool, &idx)) {
        const char *name = pool->names[idx];
        int subfd = openat(pool->dfd, name, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        if (subfd < 0) {
            if (errno == ENOENT) continue;
            delete_pool_record_error(pool, errno);
            break;
        }
        if (delete_dir_contents_fd(subfd, pool->ctx, pool->depth + 1,
                                   false, pool->progress_lock) != 0) {
            delete_pool_record_error(pool, errno);
            break;
        }
        if (g_cancelled) {
            delete_pool_record_error(pool, ECANCELED);
            break;
        }
        if (unlinkat(pool->dfd, name, AT_REMOVEDIR) != 0 && errno != ENOENT) {
            delete_pool_record_error(pool, errno);
            break;
        }
        record_delete_progress(pool->ctx, pool->progress_lock, 1, name, false);
    }
    return NULL;
}

static int run_delete_pool(int dfd, DeleteContext *ctx, int depth, pthread_mutex_t *progress_lock,
                           char **names, size_t count, size_t max_workers,
                           void *(*worker_fn)(void *)) {
    DeletePoolState pool = {
        .dfd = dfd,
        .ctx = ctx,
        .progress_lock = progress_lock,
        .depth = depth,
        .names = names,
        .count = count,
        .next_idx = 0,
        .queue_lock = PTHREAD_MUTEX_INITIALIZER,
        .first_errno = 0
    };
    size_t nworkers = count < max_workers ? count : max_workers;
    if (nworkers <= 1) {
        worker_fn(&pool);
    } else {
        pthread_t threads[MPIO_DELETE_WORKERS];
        size_t started = 0;
        for (size_t i = 0; i < nworkers; i++) {
            if (pthread_create(&threads[started], NULL, worker_fn, &pool) != 0) {
                break;
            }
            started++;
        }
        if (started == 0) {
            worker_fn(&pool);
        } else {
            for (size_t i = 0; i < started; i++) {
                pthread_join(threads[i], NULL);
            }
        }
    }
    pthread_mutex_destroy(&pool.queue_lock);
    if (pool.first_errno != 0) {
        errno = pool.first_errno;
        return -1;
    }
    return 0;
}

static int open_chain_fd(int root_dfd, char *const *chain, size_t len) {
    int fd = dup(root_dfd);
    if (fd < 0) return -1;
    for (size_t i = 0; i < len; i++) {
        int next = openat(fd, chain[i], O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        int err = errno;
        close(fd);
        if (next < 0) {
            errno = err;
            return -1;
        }
        fd = next;
    }
    return fd;
}

static int delete_deep_tree_iterative(int root_dfd, DeleteContext *ctx,
                                      pthread_mutex_t *progress_lock) {
    char **chain = NULL;
    size_t depth = 0;
    size_t cap = 0;
    int result = 0;
    int saved_errno = 0;

    while (result == 0) {
        if (g_cancelled) {
            saved_errno = ECANCELED;
            result = -1;
            break;
        }
        int cur_fd = open_chain_fd(root_dfd, chain, depth);
        if (cur_fd < 0) {
            if (errno == ENOENT && depth > 0) {
                free(chain[--depth]);
                continue;
            }
            saved_errno = errno;
            result = -1;
            break;
        }
        DIR *dir = fdopendir(cur_fd);
        if (!dir) {
            saved_errno = errno;
            close(cur_fd);
            result = -1;
            break;
        }
        // dup(root_dfd) shares the open file description's directory cursor across climbs/re-entries.
        rewinddir(dir);

        uint64_t local_done = 0;
        char last_name[256];
        last_name[0] = '\0';
        char *first_subdir = NULL;

        for (;;) {
            if (g_cancelled) {
                saved_errno = ECANCELED;
                result = -1;
                break;
            }
            errno = 0;
            struct dirent *entry = readdir(dir);
            if (!entry) {
                if (errno != 0) {
                    saved_errno = errno;
                    result = -1;
                }
                break;
            }
            if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;

            bool is_dir = false;
            if (entry->d_type == DT_DIR) {
                is_dir = true;
            } else if (entry->d_type == DT_UNKNOWN) {
                struct stat st;
                if (fstatat(cur_fd, entry->d_name, &st, AT_SYMLINK_NOFOLLOW) != 0) {
                    if (errno == ENOENT) continue;
                    saved_errno = errno;
                    result = -1;
                    break;
                }
                is_dir = S_ISDIR(st.st_mode);
            }

            if (!is_dir) {
                if (unlinkat(cur_fd, entry->d_name, 0) != 0) {
                    if (errno == ENOENT) continue;
                    if (errno == EISDIR) {
                        is_dir = true;
                    } else {
                        saved_errno = errno;
                        result = -1;
                        break;
                    }
                } else {
                    local_done++;
                    snprintf(last_name, sizeof(last_name), "%s", entry->d_name);
                    if (local_done >= 16) {
                        record_delete_progress(ctx, progress_lock, local_done, last_name, false);
                        local_done = 0;
                    }
                    continue;
                }
            }

            if (is_dir) {
                first_subdir = strdup(entry->d_name);
                if (!first_subdir) {
                    saved_errno = ENOMEM;
                    result = -1;
                }
                break;
            }
        }

        if (local_done > 0) {
            record_delete_progress(ctx, progress_lock, local_done, last_name, false);
        }
        if (closedir(dir) != 0 && result == 0) {
            saved_errno = errno;
            result = -1;
        }

        if (result != 0) {
            free(first_subdir);
            break;
        }

        if (first_subdir != NULL) {
            if (depth >= 4096) {
                free(first_subdir);
                saved_errno = ELOOP;
                result = -1;
                break;
            }
            if (depth == cap) {
                size_t new_cap = cap == 0 ? 64 : cap * 2;
                char **new_chain = (char **)realloc(chain, new_cap * sizeof(char *));
                if (!new_chain) {
                    free(first_subdir);
                    saved_errno = ENOMEM;
                    result = -1;
                    break;
                }
                chain = new_chain;
                cap = new_cap;
            }
            chain[depth++] = first_subdir;
            continue;
        }

        if (depth == 0) {
            break;
        }

        char *leaf = chain[--depth];
        int parent_fd = open_chain_fd(root_dfd, chain, depth);
        if (parent_fd < 0) {
            free(leaf);
            if (errno == ENOENT) continue;
            saved_errno = errno;
            result = -1;
            break;
        }
        int unlink_rc = unlinkat(parent_fd, leaf, AT_REMOVEDIR);
        int unlink_err = errno;
        close(parent_fd);
        if (unlink_rc != 0 && unlink_err != ENOENT) {
            free(leaf);
            saved_errno = unlink_err;
            result = -1;
            break;
        }
        record_delete_progress(ctx, progress_lock, 1, leaf, false);
        free(leaf);
    }

    for (size_t i = 0; i < depth; i++) free(chain[i]);
    free(chain);
    close(root_dfd);
    if (result != 0) {
        errno = saved_errno ? saved_errno : EIO;
        return -1;
    }
    return 0;
}

static int delete_dir_contents_fd(int dfd, DeleteContext *ctx, int depth,
                                  bool allow_parallel, pthread_mutex_t *progress_lock) {
    if (g_cancelled) { close(dfd); errno = ECANCELED; return -1; }
    if (depth >= 64) { return delete_deep_tree_iterative(dfd, ctx, progress_lock); }
    DIR *dir = fdopendir(dfd);
    if (!dir) {
        int err = errno;
        close(dfd);
        errno = err;
        return -1;
    }
    int result = 0;
    int saved_errno = 0;

    if (!allow_parallel) {
        uint64_t local_done = 0;
        char last_name[256];
        last_name[0] = '\0';
        for (;;) {
            if (g_cancelled) { saved_errno = ECANCELED; result = -1; break; }
            errno = 0;
            struct dirent *entry = readdir(dir);
            if (!entry) {
                if (errno != 0) { saved_errno = errno; result = -1; }
                break;
            }
            if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;

            bool is_dir = false;
            if (entry->d_type == DT_DIR) {
                is_dir = true;
            } else if (entry->d_type == DT_UNKNOWN) {
                struct stat st;
                if (fstatat(dfd, entry->d_name, &st, AT_SYMLINK_NOFOLLOW) != 0) {
                    if (errno == ENOENT) continue;
                    saved_errno = errno;
                    result = -1;
                    break;
                }
                is_dir = S_ISDIR(st.st_mode);
            }

            if (!is_dir) {
                if (unlinkat(dfd, entry->d_name, 0) != 0) {
                    if (errno == ENOENT) continue;
                    if (errno == EISDIR) {
                        is_dir = true;
                    } else {
                        saved_errno = errno;
                        result = -1;
                        break;
                    }
                } else {
                    local_done++;
                    snprintf(last_name, sizeof(last_name), "%s", entry->d_name);
                    if (local_done >= 16) {
                        record_delete_progress(ctx, progress_lock, local_done, last_name, false);
                        local_done = 0;
                    }
                    continue;
                }
            }

            if (local_done > 0) {
                record_delete_progress(ctx, progress_lock, local_done, last_name, false);
                local_done = 0;
            }

            int subfd = openat(dfd, entry->d_name, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
            if (subfd < 0) {
                if (errno == ENOENT) continue;
                saved_errno = errno;
                result = -1;
                break;
            }
            if (delete_dir_contents_fd(subfd, ctx, depth + 1, false, progress_lock) != 0) {
                saved_errno = errno;
                result = -1;
                break;
            }
            if (g_cancelled) { saved_errno = ECANCELED; result = -1; break; }
            if (unlinkat(dfd, entry->d_name, AT_REMOVEDIR) != 0 && errno != ENOENT) {
                saved_errno = errno;
                result = -1;
                break;
            }
            record_delete_progress(ctx, progress_lock, 1, entry->d_name, false);
        }
        if (local_done > 0) {
            record_delete_progress(ctx, progress_lock, local_done, last_name, false);
        }
    } else {
        DeleteNameList leaves = {0};
        DeleteNameList dirs = {0};
        for (;;) {
            if (g_cancelled) { saved_errno = ECANCELED; result = -1; break; }
            errno = 0;
            struct dirent *entry = readdir(dir);
            if (!entry) {
                if (errno != 0) { saved_errno = errno; result = -1; }
                break;
            }
            if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;

            bool is_dir = false;
            if (entry->d_type == DT_DIR) {
                is_dir = true;
            } else if (entry->d_type == DT_UNKNOWN) {
                struct stat st;
                if (fstatat(dfd, entry->d_name, &st, AT_SYMLINK_NOFOLLOW) != 0) {
                    if (errno == ENOENT) continue;
                    saved_errno = errno;
                    result = -1;
                    break;
                }
                is_dir = S_ISDIR(st.st_mode);
            }

            if (delete_name_list_push(is_dir ? &dirs : &leaves, entry->d_name) != 0) {
                saved_errno = ENOMEM;
                result = -1;
                break;
            }
        }

        if (result == 0 && leaves.count > 0) {
            size_t workers = leaves.count >= 16 ? MPIO_DELETE_WORKERS : 1;
            if (run_delete_pool(dfd, ctx, depth, progress_lock,
                                leaves.items, leaves.count, workers, delete_leaf_worker) != 0) {
                saved_errno = errno;
                result = -1;
            }
        }
        if (result == 0 && dirs.count == 1) {
            const char *only_dir = dirs.items[0];
            int subfd = openat(dfd, only_dir, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
            if (subfd < 0) {
                if (errno != ENOENT) { saved_errno = errno; result = -1; }
            } else if (delete_dir_contents_fd(subfd, ctx, depth + 1, true, progress_lock) != 0) {
                saved_errno = errno;
                result = -1;
            } else if (g_cancelled) {
                saved_errno = ECANCELED;
                result = -1;
            } else if (unlinkat(dfd, only_dir, AT_REMOVEDIR) != 0 && errno != ENOENT) {
                saved_errno = errno;
                result = -1;
            } else {
                record_delete_progress(ctx, progress_lock, 1, only_dir, false);
            }
        } else if (result == 0 && dirs.count >= 2) {
            if (run_delete_pool(dfd, ctx, depth, progress_lock,
                                dirs.items, dirs.count, MPIO_DELETE_WORKERS, delete_dir_worker) != 0) {
                saved_errno = errno;
                result = -1;
            }
        }
        delete_name_list_free(&leaves);
        delete_name_list_free(&dirs);
    }

    if (closedir(dir) != 0 && result == 0) return -1;
    if (result != 0) {
        errno = saved_errno ? saved_errno : EIO;
        return -1;
    }
    return 0;
}

static int delete_contents_recursive(const char *path, DeleteContext *ctx) {
    if (g_cancelled) { errno = ECANCELED; return -1; }
    struct stat st;
    if (lstat(path, &st) != 0) return errno == ENOENT ? 0 : -1;
    if (!S_ISDIR(st.st_mode)) {
        errno = ENOTDIR;
        return -1;
    }
    int dfd = open(path, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
    if (dfd < 0) return errno == ENOENT ? 0 : -1;
    pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
    int rc = delete_dir_contents_fd(dfd, ctx, 0, true, &lock);
    int err = errno;
    pthread_mutex_destroy(&lock);
    errno = err;
    return rc;
}

static int delete_recursive(const char *path, DeleteContext *ctx) {
    if (g_cancelled) { errno = ECANCELED; return -1; }
    struct stat st;
    if (lstat(path, &st) != 0) return errno == ENOENT ? 0 : -1;
    if (S_ISDIR(st.st_mode)) {
        int dfd = open(path, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        if (dfd < 0) return errno == ENOENT ? 0 : -1;
        pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
        int rc = delete_dir_contents_fd(dfd, ctx, 0, true, &lock);
        int err = errno;
        pthread_mutex_destroy(&lock);
        if (rc != 0) {
            errno = err;
            return -1;
        }
        if (g_cancelled) { errno = ECANCELED; return -1; }
        if (rmdir(path) != 0 && errno != ENOENT) return -1;
    } else {
        if (unlink(path) != 0 && errno != ENOENT) return -1;
    }
    ctx->done_items++;
    report_delete_progress(ctx, path, false);
    return 0;
}

static int move_single_item(const char *src, const char *dst,
                            uint64_t exp_files, uint64_t exp_bytes,
                            CopyContext *ctx,
                            char *out_fast_src, size_t out_fast_src_cap,
                            char *out_fast_dst, size_t out_fast_dst_cap,
                            const char **out_step) {
    if (g_cancelled) {
        if (out_step) *out_step = "cancelled";
        errno = ECANCELED;
        return -1;
    }
    if (prepare_copy_pair(src, dst, out_fast_src, out_fast_src_cap,
                          out_fast_dst, out_fast_dst_cap, ctx, out_step) != 0) {
        return -1;
    }
    if (strcmp(out_fast_src, out_fast_dst) == 0) {
        ctx->done_files += (exp_files > 0 ? exp_files : 1);
        ctx->done_bytes += exp_bytes;
        return 0;
    }
    const char *bname = strrchr(out_fast_dst, '/');
    bname = bname ? bname + 1 : out_fast_dst;
    if (rename(out_fast_src, out_fast_dst) == 0) {
        ctx->done_files += (exp_files > 0 ? exp_files : 1);
        ctx->done_bytes += exp_bytes;
        report_copy_progress(ctx, bname, false);
        return 0;
    }
    if (errno != EXDEV) {
        if (out_step) *out_step = "rename";
        return -1;
    }
    if (copy_recursive(out_fast_src, out_fast_dst, ctx) != 0) {
        if (out_step) *out_step = "copy_recursive";
        return -1;
    }
    if (g_cancelled) {
        if (out_step) *out_step = "cancelled";
        errno = ECANCELED;
        return -1;
    }
    DeleteContext dctx = {0};
    if (delete_recursive(out_fast_src, &dctx) != 0) {
        if (out_step) *out_step = "delete_src";
        return -1;
    }
    return 0;
}

static int do_move_single(const char *src, const char *dst) {
    CopyContext ctx = {0};
    char fast_src[4096] = "";
    char fast_dst[4096] = "";
    const char *fail_step = "move";
    uint64_t t0 = current_time_ms();
    printf("MPIO_PID %ld\n", (long)getpid());
    report_copy_progress(&ctx, src, true);
    int result = move_single_item(src, dst, 1ULL, 0ULL, &ctx,
                                  fast_src, sizeof(fast_src),
                                  fast_dst, sizeof(fast_dst), &fail_step);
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
        log_pair_error("Move", src, dst, fast_src[0] ? fast_src : NULL,
                       fast_dst[0] ? fast_dst : NULL, fail_step, saved_errno);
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
    bool use_stdin = (strcmp(list_path, "-") == 0);
    FILE *list = use_stdin ? stdin : fopen(list_path, "rb");
    if (!list) return 1;
    char **tokens = NULL;
    size_t count = 0;
    int read_rc = read_file_nul_tokens(list, &tokens, &count);
    if (!use_stdin) fclose(list);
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
        fast_src[0] = '\0';
        fast_dst[0] = '\0';
        const char *fail_step = "prepare";
        if (prepare_copy_pair(tokens[i], tokens[i + 1], fast_src, sizeof(fast_src),
                              fast_dst, sizeof(fast_dst), &ctx, &fail_step) != 0) {
            saved_errno = errno;
            log_pair_error("Copy", tokens[i], tokens[i + 1], fast_src[0] ? fast_src : NULL,
                           fast_dst[0] ? fast_dst : NULL, fail_step, saved_errno);
            result = -1;
            break;
        }
        if (copy_recursive(fast_src, fast_dst, &ctx) != 0) {
            saved_errno = errno;
            log_pair_error("Copy", tokens[i], tokens[i + 1], fast_src, fast_dst,
                           "copy_recursive", saved_errno);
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
    bool use_stdin = (strcmp(list_path, "-") == 0);
    FILE *list = use_stdin ? stdin : fopen(list_path, "rb");
    if (!list) return 1;
    char **tokens = NULL;
    size_t count = 0;
    int read_rc = read_file_nul_tokens(list, &tokens, &count);
    if (!use_stdin) fclose(list);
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
    char fast_src[4096], fast_dst[4096];
    for (size_t i = 0; i < count; i += 4) {
        if (g_cancelled) { errno = ECANCELED; saved_errno = ECANCELED; result = -1; break; }
        fast_src[0] = '\0';
        fast_dst[0] = '\0';
        const char *fail_step = "move";
        uint64_t exp_files = parse_u64_default(tokens[i + 2], 1ULL);
        uint64_t exp_bytes = parse_u64_default(tokens[i + 3], 0ULL);
        if (move_single_item(tokens[i], tokens[i + 1], exp_files, exp_bytes, &ctx,
                             fast_src, sizeof(fast_src), fast_dst, sizeof(fast_dst),
                             &fail_step) != 0) {
            saved_errno = errno;
            log_pair_error("Move", tokens[i], tokens[i + 1], fast_src[0] ? fast_src : NULL,
                           fast_dst[0] ? fast_dst : NULL, fail_step, saved_errno);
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

static int do_delete_mode(int count, char *paths[], bool contents_only) {
    DeleteContext ctx = {0};
    uint64_t t0 = current_time_ms();
    printf("MPIO_PID %ld\n", (long)getpid());
    report_delete_progress(&ctx, "", true);
    int result = 0;
    int first_errno = 0;
    for (int i = 0; i < count; i++) {
        if (g_cancelled) { result = -1; first_errno = ECANCELED; break; }
        char fast_path[4096];
        struct stat target_st;
        int stat_err = 0;
        if (lstat_target_path(paths[i], fast_path, sizeof(fast_path), &target_st, &stat_err) != 0) {
            if (stat_err == ENOENT) {
                continue;
            }
            if (result == 0) first_errno = stat_err;
            log_path_error(contents_only ? "Delete contents" : "Delete", paths[i], stat_err);
            result = -1;
            continue;
        }
        if (strcmp(fast_path, "/") == 0) {
            if (result == 0) first_errno = EPERM;
            log_path_error(contents_only ? "Delete contents" : "Delete", paths[i], EPERM);
            result = -1;
            continue;
        }
        int rc = contents_only
                ? delete_contents_recursive(fast_path, &ctx)
                : delete_recursive(fast_path, &ctx);
        if (rc != 0) {
            int err = errno;
            if (result == 0) first_errno = err;
            log_path_error(contents_only ? "Delete contents" : "Delete", fast_path, err);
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

static int do_delete(int count, char *paths[]) {
    return do_delete_mode(count, paths, false);
}

static int do_delete_contents(int count, char *paths[]) {
    return do_delete_mode(count, paths, true);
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

typedef struct {
    uint32_t state[4];
    uint64_t count;
    uint8_t buf[64];
} MpMd5Ctx;

typedef struct {
    uint32_t state[5];
    uint64_t count;
    uint8_t buf[64];
} MpSha1Ctx;

typedef struct {
    uint32_t state[8];
    uint64_t count;
    uint8_t buf[64];
} MpSha256Ctx;

typedef struct {
    uint64_t state[8];
    uint64_t count_lo;
    uint64_t count_hi;
    uint8_t buf[128];
} MpSha512Ctx;

static inline uint32_t rotl32(uint32_t x, unsigned n) { return (x << n) | (x >> (32U - n)); }
static inline uint32_t rotr32(uint32_t x, unsigned n) { return (x >> n) | (x << (32U - n)); }
static inline uint64_t rotr64(uint64_t x, unsigned n) { return (x >> n) | (x << (64U - n)); }

static uint32_t load_le32(const uint8_t *p) {
    return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) | ((uint32_t)p[3] << 24);
}
static uint32_t load_be32(const uint8_t *p) {
    return ((uint32_t)p[0] << 24) | ((uint32_t)p[1] << 16) | ((uint32_t)p[2] << 8) | (uint32_t)p[3];
}
static uint64_t load_be64(const uint8_t *p) {
    return ((uint64_t)p[0] << 56) | ((uint64_t)p[1] << 48) | ((uint64_t)p[2] << 40) | ((uint64_t)p[3] << 32)
         | ((uint64_t)p[4] << 24) | ((uint64_t)p[5] << 16) | ((uint64_t)p[6] << 8) | (uint64_t)p[7];
}
static void store_le32(uint8_t *p, uint32_t v) {
    p[0] = (uint8_t)v; p[1] = (uint8_t)(v >> 8); p[2] = (uint8_t)(v >> 16); p[3] = (uint8_t)(v >> 24);
}
static void store_le64(uint8_t *p, uint64_t v) {
    for (int i = 0; i < 8; i++) p[i] = (uint8_t)(v >> (i * 8));
}
static void store_be32(uint8_t *p, uint32_t v) {
    p[0] = (uint8_t)(v >> 24); p[1] = (uint8_t)(v >> 16); p[2] = (uint8_t)(v >> 8); p[3] = (uint8_t)v;
}
static void store_be64(uint8_t *p, uint64_t v) {
    for (int i = 0; i < 8; i++) p[i] = (uint8_t)(v >> ((7 - i) * 8));
}

static uint32_t mp_crc32_update(uint32_t crc, const uint8_t *data, size_t len) {
    static uint32_t table[256];
    static int init = 0;
    if (!init) {
        for (uint32_t i = 0; i < 256U; i++) {
            uint32_t c = i;
            for (int k = 0; k < 8; k++) c = (c & 1U) ? (0xEDB88320U ^ (c >> 1)) : (c >> 1);
            table[i] = c;
        }
        init = 1;
    }
    crc ^= 0xFFFFFFFFU;
    for (size_t i = 0; i < len; i++) crc = table[(crc ^ data[i]) & 0xFFU] ^ (crc >> 8);
    return crc ^ 0xFFFFFFFFU;
}

static void mp_md5_init(MpMd5Ctx *ctx) {
    ctx->state[0] = 0x67452301U; ctx->state[1] = 0xEFCDAB89U;
    ctx->state[2] = 0x98BADCFEU; ctx->state[3] = 0x10325476U;
    ctx->count = 0;
}

static void mp_md5_transform(uint32_t state[4], const uint8_t block[64]) {
    static const uint32_t k[64] = {
        0xd76aa478U,0xe8c7b756U,0x242070dbU,0xc1bdceeeU,0xf57c0fafU,0x4787c62aU,0xa8304613U,0xfd469501U,
        0x698098d8U,0x8b44f7afU,0xffff5bb1U,0x895cd7beU,0x6b901122U,0xfd987193U,0xa679438eU,0x49b40821U,
        0xf61e2562U,0xc040b340U,0x265e5a51U,0xe9b6c7aaU,0xd62f105dU,0x02441453U,0xd8a1e681U,0xe7d3fbc8U,
        0x21e1cde6U,0xc33707d6U,0xf4d50d87U,0x455a14edU,0xa9e3e905U,0xfcefa3f8U,0x676f02d9U,0x8d2a4c8aU,
        0xfffa3942U,0x8771f681U,0x6d9d6122U,0xfde5380cU,0xa4beea44U,0x4bdecfa9U,0xf6bb4b60U,0xbebfbc70U,
        0x289b7ec6U,0xeaa127faU,0xd4ef3085U,0x04881d05U,0xd9d4d039U,0xe6db99e5U,0x1fa27cf8U,0xc4ac5665U,
        0xf4292244U,0x432aff97U,0xab9423a7U,0xfc93a039U,0x655b59c3U,0x8f0ccc92U,0xffeff47dU,0x85845dd1U,
        0x6fa87e4fU,0xfe2ce6e0U,0xa3014314U,0x4e0811a1U,0xf7537e82U,0xbd3af235U,0x2ad7d2bbU,0xeb86d391U
    };
    static const unsigned r[64] = {
        7,12,17,22,7,12,17,22,7,12,17,22,7,12,17,22,
        5, 9,14,20,5, 9,14,20,5, 9,14,20,5, 9,14,20,
        4,11,16,23,4,11,16,23,4,11,16,23,4,11,16,23,
        6,10,15,21,6,10,15,21,6,10,15,21,6,10,15,21
    };
    uint32_t m[16];
    for (int i = 0; i < 16; i++) m[i] = load_le32(block + i * 4);
    uint32_t a = state[0], b = state[1], c = state[2], d = state[3];
    for (int i = 0; i < 64; i++) {
        uint32_t f, g;
        if (i < 16)      { f = (b & c) | ((~b) & d); g = (uint32_t)i; }
        else if (i < 32) { f = (d & b) | ((~d) & c); g = (uint32_t)((5 * i + 1) & 15); }
        else if (i < 48) { f = b ^ c ^ d;            g = (uint32_t)((3 * i + 5) & 15); }
        else             { f = c ^ (b | (~d));       g = (uint32_t)((7 * i) & 15); }
        uint32_t temp = d;
        d = c; c = b;
        b = b + rotl32(a + f + k[i] + m[g], r[i]);
        a = temp;
    }
    state[0] += a; state[1] += b; state[2] += c; state[3] += d;
}

static void mp_md5_update(MpMd5Ctx *ctx, const uint8_t *data, size_t len) {
    size_t idx = (size_t)(ctx->count & 63ULL);
    ctx->count += (uint64_t)len;
    size_t i = 0;
    if (idx > 0 && idx + len >= 64) {
        memcpy(ctx->buf + idx, data, 64 - idx);
        mp_md5_transform(ctx->state, ctx->buf);
        i = 64 - idx;
        idx = 0;
    }
    while (i + 64 <= len) { mp_md5_transform(ctx->state, data + i); i += 64; }
    if (i < len) memcpy(ctx->buf + idx, data + i, len - i);
}

static void mp_md5_final(MpMd5Ctx *ctx, uint8_t out[16]) {
    uint64_t bits = ctx->count * 8ULL;
    size_t idx = (size_t)(ctx->count & 63ULL);
    ctx->buf[idx++] = 0x80;
    if (idx > 56) {
        memset(ctx->buf + idx, 0, 64 - idx);
        mp_md5_transform(ctx->state, ctx->buf);
        idx = 0;
    }
    memset(ctx->buf + idx, 0, 56 - idx);
    store_le64(ctx->buf + 56, bits);
    mp_md5_transform(ctx->state, ctx->buf);
    for (int i = 0; i < 4; i++) store_le32(out + i * 4, ctx->state[i]);
}

static void mp_sha1_init(MpSha1Ctx *ctx) {
    ctx->state[0] = 0x67452301U; ctx->state[1] = 0xEFCDAB89U;
    ctx->state[2] = 0x98BADCFEU; ctx->state[3] = 0x10325476U;
    ctx->state[4] = 0xC3D2E1F0U; ctx->count = 0;
}

static void mp_sha1_transform(uint32_t state[5], const uint8_t block[64]) {
    uint32_t w[80];
    for (int i = 0; i < 16; i++) w[i] = load_be32(block + i * 4);
    for (int i = 16; i < 80; i++) w[i] = rotl32(w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16], 1);
    uint32_t a = state[0], b = state[1], c = state[2], d = state[3], e = state[4];
    for (int i = 0; i < 80; i++) {
        uint32_t f, k;
        if (i < 20)      { f = (b & c) | ((~b) & d);          k = 0x5A827999U; }
        else if (i < 40) { f = b ^ c ^ d;                     k = 0x6ED9EBA1U; }
        else if (i < 60) { f = (b & c) | (b & d) | (c & d);   k = 0x8F1BBCDCU; }
        else             { f = b ^ c ^ d;                     k = 0xCA62C1D6U; }
        uint32_t temp = rotl32(a, 5) + f + e + k + w[i];
        e = d; d = c; c = rotl32(b, 30); b = a; a = temp;
    }
    state[0] += a; state[1] += b; state[2] += c; state[3] += d; state[4] += e;
}

static void mp_sha1_update(MpSha1Ctx *ctx, const uint8_t *data, size_t len) {
    size_t idx = (size_t)(ctx->count & 63ULL);
    ctx->count += (uint64_t)len;
    size_t i = 0;
    if (idx > 0 && idx + len >= 64) {
        memcpy(ctx->buf + idx, data, 64 - idx);
        mp_sha1_transform(ctx->state, ctx->buf);
        i = 64 - idx; idx = 0;
    }
    while (i + 64 <= len) { mp_sha1_transform(ctx->state, data + i); i += 64; }
    if (i < len) memcpy(ctx->buf + idx, data + i, len - i);
}

static void mp_sha1_final(MpSha1Ctx *ctx, uint8_t out[20]) {
    uint64_t bits = ctx->count * 8ULL;
    size_t idx = (size_t)(ctx->count & 63ULL);
    ctx->buf[idx++] = 0x80;
    if (idx > 56) {
        memset(ctx->buf + idx, 0, 64 - idx);
        mp_sha1_transform(ctx->state, ctx->buf);
        idx = 0;
    }
    memset(ctx->buf + idx, 0, 56 - idx);
    store_be64(ctx->buf + 56, bits);
    mp_sha1_transform(ctx->state, ctx->buf);
    for (int i = 0; i < 5; i++) store_be32(out + i * 4, ctx->state[i]);
}

static void mp_sha256_init(MpSha256Ctx *ctx) {
    ctx->state[0] = 0x6a09e667U; ctx->state[1] = 0xbb67ae85U;
    ctx->state[2] = 0x3c6ef372U; ctx->state[3] = 0xa54ff53aU;
    ctx->state[4] = 0x510e527fU; ctx->state[5] = 0x9b05688cU;
    ctx->state[6] = 0x1f83d9abU; ctx->state[7] = 0x5be0cd19U;
    ctx->count = 0;
}

static void mp_sha256_transform(uint32_t state[8], const uint8_t block[64]) {
    static const uint32_t k[64] = {
        0x428a2f98U,0x71374491U,0xb5c0fbcfU,0xe9b5dba5U,0x3956c25bU,0x59f111f1U,0x923f82a4U,0xab1c5ed5U,
        0xd807aa98U,0x12835b01U,0x243185beU,0x550c7dc3U,0x72be5d74U,0x80deb1feU,0x9bdc06a7U,0xc19bf174U,
        0xe49b69c1U,0xefbe4786U,0x0fc19dc6U,0x240ca1ccU,0x2de92c6fU,0x4a7484aaU,0x5cb0a9dcU,0x76f988daU,
        0x983e5152U,0xa831c66dU,0xb00327c8U,0xbf597fc7U,0xc6e00bf3U,0xd5a79147U,0x06ca6351U,0x14292967U,
        0x27b70a85U,0x2e1b2138U,0x4d2c6dfcU,0x53380d13U,0x650a7354U,0x766a0abbU,0x81c2c92eU,0x92722c85U,
        0xa2bfe8a1U,0xa81a664bU,0xc24b8b70U,0xc76c51a3U,0xd192e819U,0xd6990624U,0xf40e3585U,0x106aa070U,
        0x19a4c116U,0x1e376c08U,0x2748774cU,0x34b0bcb5U,0x391c0cb3U,0x4ed8aa4aU,0x5b9cca4fU,0x682e6ff3U,
        0x748f82eeU,0x78a5636fU,0x84c87814U,0x8cc70208U,0x90befffaU,0xa4506cebU,0xbef9a3f7U,0xc67178f2U
    };
    uint32_t w[64];
    for (int i = 0; i < 16; i++) w[i] = load_be32(block + i * 4);
    for (int i = 16; i < 64; i++) {
        uint32_t s0 = rotr32(w[i - 15], 7) ^ rotr32(w[i - 15], 18) ^ (w[i - 15] >> 3);
        uint32_t s1 = rotr32(w[i - 2], 17) ^ rotr32(w[i - 2], 19) ^ (w[i - 2] >> 10);
        w[i] = w[i - 16] + s0 + w[i - 7] + s1;
    }
    uint32_t a=state[0], b=state[1], c=state[2], d=state[3], e=state[4], f=state[5], g=state[6], h=state[7];
    for (int i = 0; i < 64; i++) {
        uint32_t S1 = rotr32(e, 6) ^ rotr32(e, 11) ^ rotr32(e, 25);
        uint32_t ch = (e & f) ^ ((~e) & g);
        uint32_t t1 = h + S1 + ch + k[i] + w[i];
        uint32_t S0 = rotr32(a, 2) ^ rotr32(a, 13) ^ rotr32(a, 22);
        uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
        uint32_t t2 = S0 + maj;
        h = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2;
    }
    state[0]+=a; state[1]+=b; state[2]+=c; state[3]+=d; state[4]+=e; state[5]+=f; state[6]+=g; state[7]+=h;
}

static void mp_sha256_update(MpSha256Ctx *ctx, const uint8_t *data, size_t len) {
    size_t idx = (size_t)(ctx->count & 63ULL);
    ctx->count += (uint64_t)len;
    size_t i = 0;
    if (idx > 0 && idx + len >= 64) {
        memcpy(ctx->buf + idx, data, 64 - idx);
        mp_sha256_transform(ctx->state, ctx->buf);
        i = 64 - idx; idx = 0;
    }
    while (i + 64 <= len) { mp_sha256_transform(ctx->state, data + i); i += 64; }
    if (i < len) memcpy(ctx->buf + idx, data + i, len - i);
}

static void mp_sha256_final(MpSha256Ctx *ctx, uint8_t out[32]) {
    uint64_t bits = ctx->count * 8ULL;
    size_t idx = (size_t)(ctx->count & 63ULL);
    ctx->buf[idx++] = 0x80;
    if (idx > 56) {
        memset(ctx->buf + idx, 0, 64 - idx);
        mp_sha256_transform(ctx->state, ctx->buf);
        idx = 0;
    }
    memset(ctx->buf + idx, 0, 56 - idx);
    store_be64(ctx->buf + 56, bits);
    mp_sha256_transform(ctx->state, ctx->buf);
    for (int i = 0; i < 8; i++) store_be32(out + i * 4, ctx->state[i]);
}

static void mp_sha512_init(MpSha512Ctx *ctx) {
    ctx->state[0] = 0x6a09e667f3bcc908ULL; ctx->state[1] = 0xbb67ae8584caa73bULL;
    ctx->state[2] = 0x3c6ef372fe94f82bULL; ctx->state[3] = 0xa54ff53a5f1d36f1ULL;
    ctx->state[4] = 0x510e527fade682d1ULL; ctx->state[5] = 0x9b05688c2b3e6c1fULL;
    ctx->state[6] = 0x1f83d9abfb41bd6bULL; ctx->state[7] = 0x5be0cd19137e2179ULL;
    ctx->count_lo = 0; ctx->count_hi = 0;
}

static void mp_sha512_transform(uint64_t state[8], const uint8_t block[128]) {
    static const uint64_t k[80] = {
        0x428a2f98d728ae22ULL,0x7137449123ef65cdULL,0xb5c0fbcfec4d3b2fULL,0xe9b5dba58189dbbcULL,
        0x3956c25bf348b538ULL,0x59f111f1b605d019ULL,0x923f82a4af194f9bULL,0xab1c5ed5da6d8118ULL,
        0xd807aa98a3030242ULL,0x12835b0145706fbeULL,0x243185be4ee4b28cULL,0x550c7dc3d5ffb4e2ULL,
        0x72be5d74f27b896fULL,0x80deb1fe3b1696b1ULL,0x9bdc06a725c71235ULL,0xc19bf174cf692694ULL,
        0xe49b69c19ef14ad2ULL,0xefbe4786384f25e3ULL,0x0fc19dc68b8cd5b5ULL,0x240ca1cc77ac9c65ULL,
        0x2de92c6f592b0275ULL,0x4a7484aa6ea6e483ULL,0x5cb0a9dcbd41fbd4ULL,0x76f988da831153b5ULL,
        0x983e5152ee66dfabULL,0xa831c66d2db43210ULL,0xb00327c898fb213fULL,0xbf597fc7beef0ee4ULL,
        0xc6e00bf33da88fc2ULL,0xd5a79147930aa725ULL,0x06ca6351e003826fULL,0x142929670a0e6e70ULL,
        0x27b70a8546d22ffcULL,0x2e1b21385c26c926ULL,0x4d2c6dfc5ac42aedULL,0x53380d139d95b3dfULL,
        0x650a73548baf63deULL,0x766a0abb3c77b2a8ULL,0x81c2c92e47edaee6ULL,0x92722c851482353bULL,
        0xa2bfe8a14cf10364ULL,0xa81a664bbc423001ULL,0xc24b8b70d0f89791ULL,0xc76c51a30654be30ULL,
        0xd192e819d6ef5218ULL,0xd69906245565a910ULL,0xf40e35855771202aULL,0x106aa07032bbd1b8ULL,
        0x19a4c116b8d2d0c8ULL,0x1e376c085141ab53ULL,0x2748774cdf8eeb99ULL,0x34b0bcb5e19b48a8ULL,
        0x391c0cb3c5c95a63ULL,0x4ed8aa4ae3418acbULL,0x5b9cca4f7763e373ULL,0x682e6ff3d6b2b8a3ULL,
        0x748f82ee5defb2fcULL,0x78a5636f43172f60ULL,0x84c87814a1f0ab72ULL,0x8cc702081a6439ecULL,
        0x90befffa23631e28ULL,0xa4506cebde82bde9ULL,0xbef9a3f7b2c67915ULL,0xc67178f2e372532bULL,
        0xca273eceea26619cULL,0xd186b8c721c0c207ULL,0xeada7dd6cde0eb1eULL,0xf57d4f7fee6ed178ULL,
        0x06f067aa72176fbaULL,0x0a637dc5a2c898a6ULL,0x113f9804bef90daeULL,0x1b710b35131c471bULL,
        0x28db77f523047d84ULL,0x32caab7b40c72493ULL,0x3c9ebe0a15c9bebcULL,0x431d67c49c100d4cULL,
        0x4cc5d4becb3e42b6ULL,0x597f299cfc657e2aULL,0x5fcb6fab3ad6faecULL,0x6c44198c4a475817ULL
    };
    uint64_t w[80];
    for (int i = 0; i < 16; i++) w[i] = load_be64(block + i * 8);
    for (int i = 16; i < 80; i++) {
        uint64_t s0 = rotr64(w[i - 15], 1) ^ rotr64(w[i - 15], 8) ^ (w[i - 15] >> 7);
        uint64_t s1 = rotr64(w[i - 2], 19) ^ rotr64(w[i - 2], 61) ^ (w[i - 2] >> 6);
        w[i] = w[i - 16] + s0 + w[i - 7] + s1;
    }
    uint64_t a=state[0], b=state[1], c=state[2], d=state[3], e=state[4], f=state[5], g=state[6], h=state[7];
    for (int i = 0; i < 80; i++) {
        uint64_t S1 = rotr64(e, 14) ^ rotr64(e, 18) ^ rotr64(e, 41);
        uint64_t ch = (e & f) ^ ((~e) & g);
        uint64_t t1 = h + S1 + ch + k[i] + w[i];
        uint64_t S0 = rotr64(a, 28) ^ rotr64(a, 34) ^ rotr64(a, 39);
        uint64_t maj = (a & b) ^ (a & c) ^ (b & c);
        uint64_t t2 = S0 + maj;
        h = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2;
    }
    state[0]+=a; state[1]+=b; state[2]+=c; state[3]+=d; state[4]+=e; state[5]+=f; state[6]+=g; state[7]+=h;
}

static void mp_sha512_update(MpSha512Ctx *ctx, const uint8_t *data, size_t len) {
    size_t idx = (size_t)(ctx->count_lo & 127ULL);
    uint64_t prev = ctx->count_lo;
    ctx->count_lo += (uint64_t)len;
    if (ctx->count_lo < prev) ctx->count_hi++;
    size_t i = 0;
    if (idx > 0 && idx + len >= 128) {
        memcpy(ctx->buf + idx, data, 128 - idx);
        mp_sha512_transform(ctx->state, ctx->buf);
        i = 128 - idx; idx = 0;
    }
    while (i + 128 <= len) { mp_sha512_transform(ctx->state, data + i); i += 128; }
    if (i < len) memcpy(ctx->buf + idx, data + i, len - i);
}

static void mp_sha512_final(MpSha512Ctx *ctx, uint8_t out[64]) {
    uint64_t bits_lo = ctx->count_lo << 3;
    uint64_t bits_hi = (ctx->count_hi << 3) | (ctx->count_lo >> 61);
    size_t idx = (size_t)(ctx->count_lo & 127ULL);
    ctx->buf[idx++] = 0x80;
    if (idx > 112) {
        memset(ctx->buf + idx, 0, 128 - idx);
        mp_sha512_transform(ctx->state, ctx->buf);
        idx = 0;
    }
    memset(ctx->buf + idx, 0, 112 - idx);
    store_be64(ctx->buf + 112, bits_hi);
    store_be64(ctx->buf + 120, bits_lo);
    mp_sha512_transform(ctx->state, ctx->buf);
    for (int i = 0; i < 8; i++) store_be64(out + i * 8, ctx->state[i]);
}

static void bytes_to_hex(const uint8_t *in, size_t len, char *out) {
    static const char hex[] = "0123456789abcdef";
    for (size_t i = 0; i < len; i++) {
        out[i * 2] = hex[(in[i] >> 4) & 0xFU];
        out[i * 2 + 1] = hex[in[i] & 0xFU];
    }
    out[len * 2] = '\0';
}

static int open_target_file_ro(const char *raw_path, int *out_errno) {
    char fast_path[4096];
    int fd = -1;
    if (resolve_fast_path(raw_path, fast_path, sizeof(fast_path)) == 0) {
        fd = open(fast_path, O_RDONLY | O_CLOEXEC);
        if (fd >= 0) return fd;
        *out_errno = errno;
        if (strcmp(fast_path, raw_path) == 0) return -1;
    } else {
        *out_errno = errno;
    }
    fd = open(raw_path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) *out_errno = errno;
    return fd;
}

static int compute_file_hashes(const char *raw_path,
                               char *out_crc32, char *out_md5, char *out_sha1,
                               char *out_sha256, char *out_sha512, int *out_errno) {
    if (!raw_path || raw_path[0] == '\0') {
        *out_errno = EINVAL;
        return -1;
    }
    int fd = open_target_file_ro(raw_path, out_errno);
    if (fd < 0) return -1;
    struct stat st;
    if (fstat(fd, &st) != 0) {
        *out_errno = errno;
        close(fd);
        return -1;
    }
    if (S_ISDIR(st.st_mode)) {
        *out_errno = EISDIR;
        close(fd);
        return -1;
    }
    if (!S_ISREG(st.st_mode)) {
        *out_errno = EINVAL;
        close(fd);
        return -1;
    }
    (void)posix_fadvise(fd, 0, 0, POSIX_FADV_SEQUENTIAL);

    uint32_t crc = 0;
    MpMd5Ctx md5; mp_md5_init(&md5);
    MpSha1Ctx sha1; mp_sha1_init(&sha1);
    MpSha256Ctx sha256; mp_sha256_init(&sha256);
    MpSha512Ctx sha512; mp_sha512_init(&sha512);

    for (;;) {
        ssize_t n = read(fd, g_io_buffer, sizeof(g_io_buffer));
        if (n < 0) {
            if (errno == EINTR) continue;
            *out_errno = errno;
            close(fd);
            return -1;
        }
        if (n == 0) break;
        const uint8_t *p = (const uint8_t *)g_io_buffer;
        crc = mp_crc32_update(crc, p, (size_t)n);
        mp_md5_update(&md5, p, (size_t)n);
        mp_sha1_update(&sha1, p, (size_t)n);
        mp_sha256_update(&sha256, p, (size_t)n);
        mp_sha512_update(&sha512, p, (size_t)n);
    }
    close(fd);

    uint8_t d_md5[16], d_sha1[20], d_sha256[32], d_sha512[64];
    mp_md5_final(&md5, d_md5);
    mp_sha1_final(&sha1, d_sha1);
    mp_sha256_final(&sha256, d_sha256);
    mp_sha512_final(&sha512, d_sha512);
    snprintf(out_crc32, 9, "%08" PRIx32, crc);
    bytes_to_hex(d_md5, sizeof(d_md5), out_md5);
    bytes_to_hex(d_sha1, sizeof(d_sha1), out_sha1);
    bytes_to_hex(d_sha256, sizeof(d_sha256), out_sha256);
    bytes_to_hex(d_sha512, sizeof(d_sha512), out_sha512);
    return 0;
}

static int do_hash_cli(const char *path) {
    char crc[9], md5[33], sha1[41], sha256[65], sha512[129];
    int err = 0;
    if (compute_file_hashes(path, crc, md5, sha1, sha256, sha512, &err) != 0) {
        fprintf(stderr, "Hash failed for %s: %s\n", path, strerror(err));
        return 1;
    }
    printf("HASH crc32=%s md5=%s sha1=%s sha256=%s sha512=%s\n",
           crc, md5, sha1, sha256, sha512);
    fflush(stdout);
    return 0;
}

static int parse_octal_mode(const char *s, mode_t *out_mode) {
    if (!s || s[0] == '\0') return -1;
    mode_t val = 0;
    size_t len = 0;
    for (const char *p = s; *p; p++) {
        if (*p < '0' || *p > '7') return -1;
        val = (val << 3) | (mode_t)(*p - '0');
        if (++len > 4) return -1;
    }
    *out_mode = val & 07777;
    return 0;
}

static int parse_uid_spec(const char *s, uid_t *out_uid) {
    if (!s || s[0] == '\0') { *out_uid = (uid_t)-1; return 0; }
    bool all_digits = true;
    for (const char *p = s; *p; p++) { if (!isdigit((unsigned char)*p)) { all_digits = false; break; } }
    if (all_digits) {
        char *end = NULL;
        unsigned long v = strtoul(s, &end, 10);
        if (end != s && *end == '\0') { *out_uid = (uid_t)v; return 0; }
    }
    struct passwd *pw = getpwnam(s);
    if (!pw) return -1;
    *out_uid = pw->pw_uid;
    return 0;
}

static int parse_gid_spec(const char *s, gid_t *out_gid) {
    if (!s || s[0] == '\0') { *out_gid = (gid_t)-1; return 0; }
    bool all_digits = true;
    for (const char *p = s; *p; p++) { if (!isdigit((unsigned char)*p)) { all_digits = false; break; } }
    if (all_digits) {
        char *end = NULL;
        unsigned long v = strtoul(s, &end, 10);
        if (end != s && *end == '\0') { *out_gid = (gid_t)v; return 0; }
    }
    struct group *gr = getgrnam(s);
    if (!gr) return -1;
    *out_gid = gr->gr_gid;
    return 0;
}

static void resolve_shared_owner(const char *dst_path, uid_t *uid, gid_t *gid, bool *is_shared) {
    *is_shared = (geteuid() == 0
            && (strncmp(dst_path, "/data/media/", 12) == 0
                || strncmp(dst_path, "/storage/emulated/", 18) == 0));
    *uid = 0;
    *gid = 0;
    if (!*is_shared) return;
    char walk[4096];
    snprintf(walk, sizeof(walk), "%s", dst_path);
    struct stat pst;
    for (;;) {
        if (stat(walk, &pst) == 0) {
            *uid = pst.st_uid;
            *gid = pst.st_gid;
            return;
        }
        char *slash = strrchr(walk, '/');
        if (!slash || slash == walk) break;
        *slash = '\0';
    }
    *uid = 1023;
    *gid = 1023;
}

static int handle_serve_stat_ext(const char *raw_path) {
    if (!raw_path || raw_path[0] == '\0') {
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }
    char target[4096];
    struct stat lst;
    int err = 0;
    if (lstat_target_path(raw_path, target, sizeof(target), &lst, &err) != 0) {
        emit_err_code(err);
        fflush(stdout);
        return 1;
    }
    bool is_link = S_ISLNK(lst.st_mode);
    bool is_dir = false, is_file = false;
    uint64_t size = 0;
    int64_t mtime_ms = 0;
    char mode_str[16];
    uid_t uid = lst.st_uid;
    gid_t gid = lst.st_gid;

    if (is_link) {
        struct stat st;
        if (stat(target, &st) == 0) {
            is_dir = S_ISDIR(st.st_mode);
            is_file = !is_dir && (S_ISREG(st.st_mode) || !S_ISFIFO(st.st_mode));
            size = (!is_dir && S_ISREG(st.st_mode)) ? (uint64_t)st.st_size : 0ULL;
            mtime_ms = stat_mtime_ms(&st);
            snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(st.st_mode & 07777));
        } else {
            is_file = true;
            mtime_ms = stat_mtime_ms(&lst);
            snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(lst.st_mode & 07777));
        }
    } else {
        is_dir = S_ISDIR(lst.st_mode);
        is_file = S_ISREG(lst.st_mode);
        size = (!is_dir && is_file) ? (uint64_t)lst.st_size : 0ULL;
        mtime_ms = stat_mtime_ms(&lst);
        snprintf(mode_str, sizeof(mode_str), "%o", (unsigned int)(lst.st_mode & 07777));
    }

    char owner_buf[64], group_buf[64];
    struct passwd *pw = getpwuid(uid);
    if (pw && pw->pw_name) snprintf(owner_buf, sizeof(owner_buf), "%s", pw->pw_name);
    else snprintf(owner_buf, sizeof(owner_buf), "%lu", (unsigned long)uid);
    struct group *gr = getgrgid(gid);
    if (gr && gr->gr_name) snprintf(group_buf, sizeof(group_buf), "%s", gr->gr_name);
    else snprintf(group_buf, sizeof(group_buf), "%lu", (unsigned long)gid);

    char link_target[4096] = "";
    if (is_link) {
        ssize_t n = readlink(target, link_target, sizeof(link_target) - 1);
        if (n >= 0) link_target[n] = '\0';
        else link_target[0] = '\0';
    }

    char selinux[256] = "";
    ssize_t sn = lgetxattr(target, "security.selinux", selinux, sizeof(selinux) - 1);
    if (sn > 0) {
        selinux[sn] = '\0';
    } else {
        selinux[0] = '\0';
    }

    printf("X 1 %d %d %d %" PRIu64 " %" PRId64 " %s %lu %lu",
           is_dir ? 1 : 0, is_file ? 1 : 0, is_link ? 1 : 0,
           size, mtime_ms, mode_str, (unsigned long)uid, (unsigned long)gid);
    putchar('\0');
    write_nul_str(owner_buf);
    write_nul_str(group_buf);
    write_nul_str(link_target);
    write_nul_str(selinux);
    fflush(stdout);
    return 1;
}

static int handle_serve_rename(char *path_buf, size_t cap) {
    char dst_buf[4096];
    int r1 = read_nul_token(path_buf, cap);
    if (r1 == 0) return 0;
    int r2 = read_nul_token(dst_buf, sizeof(dst_buf));
    if (r2 == 0) return 0;
    if (r1 < 0 || r2 < 0 || path_buf[0] == '\0' || dst_buf[0] == '\0') {
        emit_err_code(r1 < 0 || r2 < 0 ? ENAMETOOLONG : EINVAL);
        fflush(stdout);
        return 1;
    }
    char fast_old[4096], fast_new[4096];
    if (resolve_target_fast_path(path_buf, fast_old, sizeof(fast_old)) != 0
            || resolve_target_fast_path(dst_buf, fast_new, sizeof(fast_new)) != 0) {
        emit_err_code(errno);
    } else if (rename(fast_old, fast_new) != 0) {
        emit_err_code(errno);
    } else {
        write_nul_str("OK");
    }
    fflush(stdout);
    return 1;
}

static int handle_serve_mkdir(char *path_buf, size_t cap) {
    char mode_buf[32];
    int r1 = read_nul_token(path_buf, cap);
    if (r1 == 0) return 0;
    int r2 = read_nul_token(mode_buf, sizeof(mode_buf));
    if (r2 == 0) return 0;
    if (r1 < 0 || r2 < 0 || path_buf[0] == '\0') {
        emit_err_code(r1 < 0 ? ENAMETOOLONG : EINVAL);
        fflush(stdout);
        return 1;
    }
    mode_t custom_mode = 0755;
    bool has_custom_mode = (mode_buf[0] != '\0');
    if (has_custom_mode && parse_octal_mode(mode_buf, &custom_mode) != 0) {
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }
    char fast_path[4096];
    if (resolve_target_fast_path(path_buf, fast_path, sizeof(fast_path)) != 0) {
        emit_err_code(errno);
        fflush(stdout);
        return 1;
    }
    uid_t uid = 0; gid_t gid = 0; bool is_shared = false;
    resolve_shared_owner(fast_path, &uid, &gid, &is_shared);
    if (mkdir_p(fast_path, uid, gid, is_shared) != 0) {
        emit_err_code(errno);
    } else if (has_custom_mode && !is_shared && chmod(fast_path, custom_mode) != 0) {
        emit_err_code(errno);
    } else {
        write_nul_str("OK");
    }
    fflush(stdout);
    return 1;
}

static int handle_serve_touch(char *path_buf, size_t cap) {
    char mtime_buf[64];
    int r1 = read_nul_token(path_buf, cap);
    if (r1 == 0) return 0;
    int r2 = read_nul_token(mtime_buf, sizeof(mtime_buf));
    if (r2 == 0) return 0;
    if (r1 < 0 || r2 < 0 || path_buf[0] == '\0') {
        emit_err_code(r1 < 0 ? ENAMETOOLONG : EINVAL);
        fflush(stdout);
        return 1;
    }
    char fast_path[4096];
    if (resolve_target_fast_path(path_buf, fast_path, sizeof(fast_path)) != 0) {
        emit_err_code(errno);
        fflush(stdout);
        return 1;
    }
    struct stat st;
    if (lstat(fast_path, &st) != 0) {
        if (errno != ENOENT) {
            emit_err_code(errno);
            fflush(stdout);
            return 1;
        }
        uid_t uid = 0; gid_t gid = 0; bool is_shared = false;
        resolve_shared_owner(fast_path, &uid, &gid, &is_shared);
        int fd = open(fast_path, O_WRONLY | O_CREAT | O_CLOEXEC, is_shared ? 0660 : 0644);
        if (fd < 0) {
            emit_err_code(errno);
            fflush(stdout);
            return 1;
        }
        if (is_shared) {
            (void)fchown(fd, uid, gid);
            (void)fchmod(fd, 0660);
        }
        close(fd);
    }
    if (mtime_buf[0] != '\0') {
        char *end = NULL;
        long long ms = strtoll(mtime_buf, &end, 10);
        if (end == mtime_buf || *end != '\0' || ms < 0) {
            emit_err_code(EINVAL);
            fflush(stdout);
            return 1;
        }
        struct timespec ts[2];
        ts[0].tv_sec = (time_t)(ms / 1000LL);
        ts[0].tv_nsec = (long)((ms % 1000LL) * 1000000LL);
        ts[1] = ts[0];
        if (utimensat(AT_FDCWD, fast_path, ts, AT_SYMLINK_NOFOLLOW) != 0) {
            emit_err_code(errno);
            fflush(stdout);
            return 1;
        }
    } else {
        if (utimensat(AT_FDCWD, fast_path, NULL, AT_SYMLINK_NOFOLLOW) != 0) {
            emit_err_code(errno);
            fflush(stdout);
            return 1;
        }
    }
    write_nul_str("OK");
    fflush(stdout);
    return 1;
}

static int handle_serve_symlink(char *target_buf, size_t cap) {
    char link_buf[4096], force_buf[16];
    int r1 = read_nul_token(target_buf, cap);
    if (r1 == 0) return 0;
    int r2 = read_nul_token(link_buf, sizeof(link_buf));
    if (r2 == 0) return 0;
    int r3 = read_nul_token(force_buf, sizeof(force_buf));
    if (r3 == 0) return 0;
    if (r1 < 0 || r2 < 0 || r3 < 0 || target_buf[0] == '\0' || link_buf[0] == '\0') {
        emit_err_code(r1 < 0 || r2 < 0 ? ENAMETOOLONG : EINVAL);
        fflush(stdout);
        return 1;
    }
    char fast_link[4096];
    if (resolve_target_fast_path(link_buf, fast_link, sizeof(fast_link)) != 0) {
        emit_err_code(errno);
        fflush(stdout);
        return 1;
    }
    if (strcmp(force_buf, "1") == 0) {
        if (unlink(fast_link) != 0 && errno != ENOENT) {
            emit_err_code(errno);
            fflush(stdout);
            return 1;
        }
    }
    if (symlink(target_buf, fast_link) != 0) {
        emit_err_code(errno);
    } else {
        write_nul_str("OK");
    }
    fflush(stdout);
    return 1;
}

static int chmod_recursive_depth(const char *path, mode_t mode, int depth) {
    if (depth > 96) { errno = ELOOP; return -1; }
    struct stat st;
    if (lstat(path, &st) != 0) return -1;
    if (S_ISLNK(st.st_mode)) return 0;
    if (chmod(path, mode) != 0) return -1;
    if (!S_ISDIR(st.st_mode)) return 0;
    DIR *dir = opendir(path);
    if (!dir) return -1;
    char *sub = malloc(4096);
    if (!sub) { closedir(dir); errno = ENOMEM; return -1; }
    int rc = 0;
    for (;;) {
        errno = 0;
        struct dirent *entry = readdir(dir);
        if (!entry) { if (errno != 0) rc = -1; break; }
        if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;
        int len = snprintf(sub, 4096, "%s/%s", path, entry->d_name);
        if (len < 0 || len >= 4096) { errno = ENAMETOOLONG; rc = -1; break; }
        if (chmod_recursive_depth(sub, mode, depth + 1) != 0) { rc = -1; break; }
    }
    int saved = errno;
    free(sub);
    if (closedir(dir) != 0 && rc == 0) return -1;
    if (rc != 0) { errno = saved; return -1; }
    return 0;
}

static int handle_serve_chmod(char *path_buf, size_t cap) {
    char mode_buf[32], rec_buf[16];
    int r1 = read_nul_token(path_buf, cap);
    if (r1 == 0) return 0;
    int r2 = read_nul_token(mode_buf, sizeof(mode_buf));
    if (r2 == 0) return 0;
    int r3 = read_nul_token(rec_buf, sizeof(rec_buf));
    if (r3 == 0) return 0;
    mode_t mode = 0;
    if (r1 < 0 || r2 < 0 || r3 < 0 || path_buf[0] == '\0' || parse_octal_mode(mode_buf, &mode) != 0) {
        emit_err_code(r1 < 0 ? ENAMETOOLONG : EINVAL);
        fflush(stdout);
        return 1;
    }
    char fast_path[4096];
    if (resolve_target_fast_path(path_buf, fast_path, sizeof(fast_path)) != 0) {
        emit_err_code(errno);
        fflush(stdout);
        return 1;
    }
    bool recursive = (strcmp(rec_buf, "1") == 0);
    int rc = recursive ? chmod_recursive_depth(fast_path, mode, 0) : chmod(fast_path, mode);
    if (rc != 0) emit_err_code(errno);
    else write_nul_str("OK");
    fflush(stdout);
    return 1;
}

static int chown_recursive_depth(const char *path, uid_t uid, gid_t gid, int depth) {
    if (depth > 96) { errno = ELOOP; return -1; }
    struct stat st;
    if (lstat(path, &st) != 0) return -1;
    if (lchown(path, uid, gid) != 0) return -1;
    if (!S_ISDIR(st.st_mode)) return 0;
    DIR *dir = opendir(path);
    if (!dir) return -1;
    char *sub = malloc(4096);
    if (!sub) { closedir(dir); errno = ENOMEM; return -1; }
    int rc = 0;
    for (;;) {
        errno = 0;
        struct dirent *entry = readdir(dir);
        if (!entry) { if (errno != 0) rc = -1; break; }
        if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;
        int len = snprintf(sub, 4096, "%s/%s", path, entry->d_name);
        if (len < 0 || len >= 4096) { errno = ENAMETOOLONG; rc = -1; break; }
        if (chown_recursive_depth(sub, uid, gid, depth + 1) != 0) { rc = -1; break; }
    }
    int saved = errno;
    free(sub);
    if (closedir(dir) != 0 && rc == 0) return -1;
    if (rc != 0) { errno = saved; return -1; }
    return 0;
}

static int handle_serve_chown(char *path_buf, size_t cap) {
    char owner_buf[128], group_buf[128], rec_buf[16];
    int r1 = read_nul_token(path_buf, cap);
    if (r1 == 0) return 0;
    int r2 = read_nul_token(owner_buf, sizeof(owner_buf));
    if (r2 == 0) return 0;
    int r3 = read_nul_token(group_buf, sizeof(group_buf));
    if (r3 == 0) return 0;
    int r4 = read_nul_token(rec_buf, sizeof(rec_buf));
    if (r4 == 0) return 0;
    uid_t uid = (uid_t)-1;
    gid_t gid = (gid_t)-1;
    if (r1 < 0 || r2 < 0 || r3 < 0 || r4 < 0 || path_buf[0] == '\0'
            || parse_uid_spec(owner_buf, &uid) != 0 || parse_gid_spec(group_buf, &gid) != 0
            || (uid == (uid_t)-1 && gid == (gid_t)-1)) {
        emit_err_code(r1 < 0 ? ENAMETOOLONG : EINVAL);
        fflush(stdout);
        return 1;
    }
    char fast_path[4096];
    if (resolve_target_fast_path(path_buf, fast_path, sizeof(fast_path)) != 0) {
        emit_err_code(errno);
        fflush(stdout);
        return 1;
    }
    bool recursive = (strcmp(rec_buf, "1") == 0);
    int rc = recursive ? chown_recursive_depth(fast_path, uid, gid, 0) : lchown(fast_path, uid, gid);
    if (rc != 0) emit_err_code(errno);
    else write_nul_str("OK");
    fflush(stdout);
    return 1;
}

static int handle_serve_statvfs(const char *raw_path) {
    if (!raw_path || raw_path[0] == '\0') {
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }
    char target[4096];
    struct statvfs vfs;
    bool ok = false;
    int err = 0;
    if (resolve_fast_path(raw_path, target, sizeof(target)) == 0 && statvfs(target, &vfs) == 0) {
        ok = true;
    } else {
        err = errno;
        if (statvfs(raw_path, &vfs) == 0) ok = true;
        else err = errno;
    }
    if (!ok) {
        emit_err_code(err);
    } else {
        uint64_t bsz = vfs.f_frsize ? (uint64_t)vfs.f_frsize : (uint64_t)vfs.f_bsize;
        uint64_t total = (uint64_t)vfs.f_blocks * bsz;
        uint64_t freeb = (uint64_t)vfs.f_bfree * bsz;
        uint64_t avail = (uint64_t)vfs.f_bavail * bsz;
        printf("V %" PRIu64 " %" PRIu64 " %" PRIu64, total, freeb, avail);
        putchar('\0');
    }
    fflush(stdout);
    return 1;
}

static int handle_serve_hash(const char *raw_path) {
    char crc[9], md5[33], sha1[41], sha256[65], sha512[129];
    int err = 0;
    if (compute_file_hashes(raw_path, crc, md5, sha1, sha256, sha512, &err) != 0) {
        emit_err_code(err);
    } else {
        printf("H %s %s %s %s %s", crc, md5, sha1, sha256, sha512);
        putchar('\0');
    }
    fflush(stdout);
    return 1;
}

static bool ci_contains(const char *haystack, const char *needle) {
    if (!needle || needle[0] == '\0') return true;
    size_t nlen = strlen(needle);
    for (const char *h = haystack; *h; h++) {
        size_t i = 0;
        while (i < nlen && h[i] && tolower((unsigned char)h[i]) == tolower((unsigned char)needle[i])) i++;
        if (i == nlen) return true;
    }
    return false;
}

static bool match_wildcard(const char *pat, const char *str, bool match_case) {
    const char *star = NULL, *ss = str;
    while (*str) {
        if (*pat == '*') { star = pat++; ss = str; }
        else if (*pat == '?' || (*pat == *str)
                 || (!match_case && tolower((unsigned char)*pat) == tolower((unsigned char)*str))) {
            pat++; str++;
        } else if (star) { pat = star + 1; str = ++ss; }
        else return false;
    }
    while (*pat == '*') pat++;
    return *pat == '\0';
}

static bool buf_contains(const char *buf, size_t blen, const char *needle, size_t nlen, bool match_case) {
    if (nlen == 0) return true;
    if (blen < nlen) return false;
    size_t limit = blen - nlen;
    unsigned char first = match_case ? (unsigned char)needle[0] : (unsigned char)tolower((unsigned char)needle[0]);
    for (size_t i = 0; i <= limit; i++) {
        unsigned char c = match_case ? (unsigned char)buf[i] : (unsigned char)tolower((unsigned char)buf[i]);
        if (c != first) continue;
        if (match_case) {
            if (memcmp(buf + i, needle, nlen) == 0) return true;
        } else {
            size_t j = 1;
            while (j < nlen && tolower((unsigned char)buf[i + j]) == tolower((unsigned char)needle[j])) j++;
            if (j == nlen) return true;
        }
    }
    return false;
}

static bool grep_file_at(int dfd, const char *name, uint64_t size, const char *needle, size_t nlen, bool match_case) {
    if (nlen == 0) return true;
    if (size < (uint64_t)nlen || size > 10485760ULL) return false;
    int fd = openat(dfd, name, O_RDONLY | O_NOFOLLOW | O_CLOEXEC);
    if (fd < 0) return false;
    size_t overlap = nlen > 1 ? nlen - 1 : 0;
    size_t chunk_cap = 65536;
    char *buf = malloc(chunk_cap + overlap);
    if (!buf) { close(fd); return false; }
    size_t carry = 0;
    bool found = false;
    for (;;) {
        ssize_t n = read(fd, buf + carry, chunk_cap);
        if (n < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (n == 0) break;
        size_t total = carry + (size_t)n;
        if (buf_contains(buf, total, needle, nlen, match_case)) {
            found = true;
            break;
        }
        if (overlap > 0 && total >= overlap) {
            memmove(buf, buf + total - overlap, overlap);
            carry = overlap;
        } else {
            carry = 0;
        }
    }
    free(buf);
    close(fd);
    return found;
}

typedef struct {
    const char *query;
    const char *text_inside;
    size_t text_len;
    bool subfolders;
    bool match_case;
    bool is_regex;
    bool is_wildcard;
    regex_t re;
    int64_t min_size;
    int64_t max_size;
    uint64_t max_results;
    uint64_t hits;
} FindOpts;

static void find_fd_recursive(int dfd, const char *display_dir, int root_kind, int depth, FindOpts *opts) {
    if (g_cancelled || opts->hits >= opts->max_results) { close(dfd); return; }
    DIR *dir = fdopendir(dfd);
    if (!dir) { close(dfd); return; }
    int cur_fd = dirfd(dir);
    for (;;) {
        if (g_cancelled || opts->hits >= opts->max_results) break;
        errno = 0;
        struct dirent *entry = readdir(dir);
        if (!entry) break;
        const char *name = entry->d_name;
        if (name[0] == '.' && (name[1] == '\0' || (name[1] == '.' && name[2] == '\0'))) continue;
        if ((root_kind == 1 && virtual_root_name(name))
                || (root_kind == 2 && virtual_mnt_name(name))) {
            continue;
        }

        struct stat lst;
        if (fstatat(cur_fd, name, &lst, AT_SYMLINK_NOFOLLOW) != 0) continue;
        bool is_link = S_ISLNK(lst.st_mode);
        bool is_dir = S_ISDIR(lst.st_mode);
        bool is_file = S_ISREG(lst.st_mode);
        uint64_t size = is_file ? (uint64_t)lst.st_size : 0ULL;
        int64_t mtime_ms = stat_mtime_ms(&lst);
        unsigned int mode_val = (unsigned int)(lst.st_mode & 07777);

        if (!is_link && !is_dir && !is_file) continue;

        bool name_ok;
        if (opts->query[0] == '\0') {
            name_ok = true;
        } else if (opts->is_regex) {
            name_ok = (regexec(&opts->re, name, 0, NULL, 0) == 0);
        } else if (opts->is_wildcard) {
            name_ok = match_wildcard(opts->query, name, opts->match_case);
        } else {
            name_ok = opts->match_case ? (strstr(name, opts->query) != NULL) : ci_contains(name, opts->query);
        }

        bool size_ok = true;
        if (is_file && (opts->min_size >= 0 || opts->max_size >= 0)) {
            if (opts->min_size >= 0 && (int64_t)size < opts->min_size) size_ok = false;
            if (opts->max_size >= 0 && (int64_t)size > opts->max_size) size_ok = false;
        } else if (!is_file && (opts->min_size >= 0 || opts->max_size >= 0)) {
            // Leave directories out when a file size filter is active.
            size_ok = false;
        }

        bool text_ok = true;
        if (opts->text_len > 0) {
            text_ok = is_file && !is_link
                    && grep_file_at(cur_fd, name, size, opts->text_inside, opts->text_len, opts->match_case);
        }

        size_t full_cap = strlen(display_dir) + 1 + strlen(name) + 1;
        char *full_path = NULL;
        if (name_ok && size_ok && text_ok) {
            full_path = malloc(full_cap);
            if (full_path) {
                snprintf(full_path, full_cap, "%s%s%s",
                         strcmp(display_dir, "/") == 0 ? "" : display_dir, "/", name);
                printf("F %d %d %d %" PRIu64 " %" PRId64 " %o",
                       is_dir ? 1 : 0, is_file ? 1 : 0, is_link ? 1 : 0,
                       size, mtime_ms, mode_val);
                putchar('\0');
                write_nul_str(full_path);
                opts->hits++;
            }
        }

        if (opts->subfolders && is_dir && !is_link && depth < 96 && opts->hits < opts->max_results) {
            if (!full_path) {
                full_path = malloc(full_cap);
                if (full_path) {
                    snprintf(full_path, full_cap, "%s%s%s",
                             strcmp(display_dir, "/") == 0 ? "" : display_dir, "/", name);
                }
            }
            if (full_path) {
                int subfd = openat(cur_fd, name, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
                if (subfd >= 0) {
                    int sub_kind = (root_kind == 1 && strcmp(name, "mnt") == 0) ? 2 : 0;
                    find_fd_recursive(subfd, full_path, sub_kind, depth + 1, opts);
                }
            }
        }
        free(full_path);
    }
    closedir(dir);
}

static int64_t parse_i64_default(const char *s, int64_t def_val) {
    if (!s || s[0] == '\0') return def_val;
    char *end = NULL;
    long long v = strtoll(s, &end, 10);
    if (end == s || *end != '\0') return def_val;
    return (int64_t)v;
}

static int handle_serve_find(char *dir_buf, size_t cap) {
    char query_buf[1024], flags_buf[32], text_buf[2048], min_buf[64], max_buf[64], limit_buf[64];
    int r1 = read_nul_token(dir_buf, cap);       if (r1 == 0) return 0;
    int r2 = read_nul_token(query_buf, sizeof(query_buf)); if (r2 == 0) return 0;
    int r3 = read_nul_token(flags_buf, sizeof(flags_buf)); if (r3 == 0) return 0;
    int r4 = read_nul_token(text_buf, sizeof(text_buf));   if (r4 == 0) return 0;
    int r5 = read_nul_token(min_buf, sizeof(min_buf));     if (r5 == 0) return 0;
    int r6 = read_nul_token(max_buf, sizeof(max_buf));     if (r6 == 0) return 0;
    int r7 = read_nul_token(limit_buf, sizeof(limit_buf)); if (r7 == 0) return 0;

    if (r1 < 0 || r2 < 0 || r3 < 0 || r4 < 0 || r5 < 0 || r6 < 0 || r7 < 0 || dir_buf[0] == '\0') {
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }

    char clean_dir[4096];
    if (normalize_clean_path(dir_buf, clean_dir, sizeof(clean_dir)) != 0) {
        emit_err_code(errno);
        fflush(stdout);
        return 1;
    }

    uint64_t flags = parse_u64_default(flags_buf, 0ULL);
    FindOpts opts;
    memset(&opts, 0, sizeof(opts));
    opts.query = query_buf;
    opts.text_inside = text_buf;
    opts.text_len = strlen(text_buf);
    opts.subfolders = (flags & 1ULL) != 0;
    opts.match_case = (flags & 2ULL) != 0;
    opts.is_regex = (flags & 4ULL) != 0 && query_buf[0] != '\0';
    opts.is_wildcard = !opts.is_regex && (flags & 8ULL) != 0 && query_buf[0] != '\0';
    opts.min_size = parse_i64_default(min_buf, -1LL);
    opts.max_size = parse_i64_default(max_buf, -1LL);
    uint64_t max_res = parse_u64_default(limit_buf, 500ULL);
    opts.max_results = max_res > 0ULL ? max_res : 500ULL;

    if (opts.is_regex) {
        int cflags = REG_EXTENDED | REG_NOSUB | (opts.match_case ? 0 : REG_ICASE);
        if (regcomp(&opts.re, opts.query, cflags) != 0) {
            emit_err_code(EINVAL);
            fflush(stdout);
            return 1;
        }
    }

    int open_err = 0;
    char target[4096];
    struct stat lst;
    int root_fd = -1;
    if (lstat_target_path(clean_dir, target, sizeof(target), &lst, &open_err) == 0) {
        root_fd = open(target, O_RDONLY | O_DIRECTORY | O_CLOEXEC);
        if (root_fd < 0) open_err = errno;
    }
    if (root_fd < 0) {
        if (opts.is_regex) regfree(&opts.re);
        emit_err_code(open_err ? open_err : ENOTDIR);
        fflush(stdout);
        return 1;
    }

    int root_kind = (strcmp(clean_dir, "/") == 0) ? 1 : (strcmp(clean_dir, "/mnt") == 0 ? 2 : 0);
    find_fd_recursive(root_fd, clean_dir, root_kind, 0, &opts);
    if (opts.is_regex) regfree(&opts.re);
    write_nul_str("OK");
    fflush(stdout);
    return 1;
}

static int handle_serve_read(char *path_buf, size_t cap) {
    char max_buf[64];
    int r1 = read_nul_token(path_buf, cap); if (r1 == 0) return 0;
    int r2 = read_nul_token(max_buf, sizeof(max_buf)); if (r2 == 0) return 0;
    if (r1 < 0 || r2 < 0 || path_buf[0] == '\0') {
        emit_err_code(r1 < 0 ? ENAMETOOLONG : EINVAL);
        fflush(stdout);
        return 1;
    }
    uint64_t max_bytes = parse_u64_default(max_buf, 64ULL * 1024ULL * 1024ULL);
    int open_err = 0;
    int fd = open_target_file_ro(path_buf, &open_err);
    if (fd < 0) {
        emit_err_code(open_err);
        fflush(stdout);
        return 1;
    }
    struct stat st;
    if (fstat(fd, &st) != 0) {
        emit_err_code(errno);
        close(fd);
        fflush(stdout);
        return 1;
    }
    if (!S_ISREG(st.st_mode)) {
        emit_err_code(S_ISDIR(st.st_mode) ? EISDIR : EINVAL);
        close(fd);
        fflush(stdout);
        return 1;
    }
    if ((uint64_t)st.st_size > max_bytes) {
        emit_err_code(EFBIG);
        close(fd);
        fflush(stdout);
        return 1;
    }
    uint64_t total = (uint64_t)st.st_size;
    char hdr[64];
    snprintf(hdr, sizeof(hdr), "DATA %" PRIu64, total);
    write_nul_str(hdr);

    uint64_t remaining = total;
    while (remaining > 0) {
        size_t want = remaining > sizeof(g_io_buffer) ? sizeof(g_io_buffer) : (size_t)remaining;
        ssize_t n = read(fd, g_io_buffer, want);
        if (n < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (n == 0) break;
        fwrite(g_io_buffer, 1, (size_t)n, stdout);
        remaining -= (uint64_t)n;
    }
    while (remaining > 0) {
        size_t pad = remaining > sizeof(g_io_buffer) ? sizeof(g_io_buffer) : (size_t)remaining;
        memset(g_io_buffer, 0, pad);
        fwrite(g_io_buffer, 1, pad, stdout);
        remaining -= pad;
    }
    close(fd);
    fflush(stdout);
    return 1;
}

static int drain_stdin_bytes(uint64_t count) {
    uint8_t discard[8192];
    while (count > 0) {
        size_t want = count > sizeof(discard) ? sizeof(discard) : (size_t)count;
        size_t n = fread(discard, 1, want, stdin);
        if (n == 0) return 0;
        count -= (uint64_t)n;
    }
    return 1;
}

static int handle_serve_write(char *path_buf, size_t cap) {
    char len_buf[64];
    int r1 = read_nul_token(path_buf, cap); if (r1 == 0) return 0;
    int r2 = read_nul_token(len_buf, sizeof(len_buf)); if (r2 == 0) return 0;
    char *end = NULL;
    errno = 0;
    unsigned long long raw_len = strtoull(len_buf, &end, 10);
    if (r2 < 0 || len_buf[0] == '\0' || !isdigit((unsigned char)len_buf[0]) || errno == ERANGE
            || end == len_buf || *end != '\0') {
        emit_err_code(EINVAL);
        fflush(stdout);
        return 1;
    }
    uint64_t total = (uint64_t)raw_len;
    if (r1 < 0 || path_buf[0] == '\0' || total > (512ULL * 1024ULL * 1024ULL)) {
        if (!drain_stdin_bytes(total)) return 0;
        emit_err_code(r1 < 0 ? ENAMETOOLONG : (total > (512ULL * 1024ULL * 1024ULL) ? EFBIG : EINVAL));
        fflush(stdout);
        return 1;
    }
    char fast_path[4096];
    if (resolve_target_fast_path(path_buf, fast_path, sizeof(fast_path)) != 0) {
        int e = errno;
        if (!drain_stdin_bytes(total)) return 0;
        emit_err_code(e);
        fflush(stdout);
        return 1;
    }

    struct stat existing;
    bool existed = (lstat(fast_path, &existing) == 0);
    uid_t uid = 0; gid_t gid = 0; bool is_shared = false;
    resolve_shared_owner(fast_path, &uid, &gid, &is_shared);

    int fd = open(fast_path, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, is_shared ? 0660 : 0644);
    if (fd < 0) {
        int e = errno;
        if (!drain_stdin_bytes(total)) return 0;
        emit_err_code(e);
        fflush(stdout);
        return 1;
    }

    int write_err = 0;
    uint64_t remaining = total;
    while (remaining > 0) {
        size_t want = remaining > sizeof(g_io_buffer) ? sizeof(g_io_buffer) : (size_t)remaining;
        size_t got = fread(g_io_buffer, 1, want, stdin);
        if (got == 0) {
            close(fd);
            return 0;
        }
        remaining -= (uint64_t)got;
        if (write_err == 0) {
            size_t off = 0;
            while (off < got) {
                ssize_t w = write(fd, g_io_buffer + off, got - off);
                if (w < 0) {
                    if (errno == EINTR) continue;
                    write_err = errno;
                    break;
                }
                if (w == 0) {
                    write_err = EIO;
                    break;
                }
                off += (size_t)w;
            }
        }
    }
    if (write_err == 0 && !existed && is_shared) {
        (void)fchown(fd, uid, gid);
        (void)fchmod(fd, 0660);
    }
    if (write_err == 0 && flush_fd_interruptible(fd, true) != 0) {
        write_err = errno;
    }
    if (close(fd) != 0 && write_err == 0) {
        write_err = errno;
    }
    if (write_err != 0) emit_err_code(write_err);
    else write_nul_str("OK");
    fflush(stdout);
    return 1;
}

static int do_serve(void) {
    static char out_buf[65536];
    setvbuf(stdout, out_buf, _IOFBF, sizeof(out_buf));
    printf("MPIO_SERVE 3\n");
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
        if (strcmp(op, "L") == 0 || strcmp(op, "S") == 0 || strcmp(op, "X") == 0
                || strcmp(op, "V") == 0 || strcmp(op, "H") == 0) {
            int r_path = read_nul_token(path, sizeof(path));
            if (r_path == 0) break;
            if (r_path < 0) {
                emit_err_code(ENAMETOOLONG);
            } else if (op[0] == 'L') {
                emit_list_dir(path);
            } else if (op[0] == 'S') {
                emit_stat_path(path);
            } else if (op[0] == 'X') {
                handle_serve_stat_ext(path);
                continue;
            } else if (op[0] == 'V') {
                handle_serve_statvfs(path);
                continue;
            } else {
                handle_serve_hash(path);
                continue;
            }
            fflush(stdout);
            continue;
        }
        if (strcmp(op, "D") == 0) { if (!handle_serve_dirsize(path, sizeof(path))) break; continue; }
        if (strcmp(op, "B") == 0) { if (!handle_serve_batch_dirsize(path, sizeof(path))) break; continue; }
        if (strcmp(op, "R") == 0) { if (!handle_serve_rename(path, sizeof(path))) break; continue; }
        if (strcmp(op, "M") == 0) { if (!handle_serve_mkdir(path, sizeof(path))) break; continue; }
        if (strcmp(op, "T") == 0) { if (!handle_serve_touch(path, sizeof(path))) break; continue; }
        if (strcmp(op, "K") == 0) { if (!handle_serve_symlink(path, sizeof(path))) break; continue; }
        if (strcmp(op, "CM") == 0) { if (!handle_serve_chmod(path, sizeof(path))) break; continue; }
        if (strcmp(op, "CO") == 0) { if (!handle_serve_chown(path, sizeof(path))) break; continue; }
        if (strcmp(op, "F") == 0) { if (!handle_serve_find(path, sizeof(path))) break; continue; }
        if (strcmp(op, "RD") == 0) { if (!handle_serve_read(path, sizeof(path))) break; continue; }
        if (strcmp(op, "WR") == 0) { if (!handle_serve_write(path, sizeof(path))) break; continue; }
        emit_err_code(EINVAL);
        fflush(stdout);
    }
    return 0;
}

// A NUL-delimited list avoids Android's per-argument limit for large selections
// and preserves spaces, quotes and newlines without invoking a shell per file.
static int from_path_list(const char *command, const char *list_path) {
    bool use_stdin = (strcmp(list_path, "-") == 0);
    FILE *list = use_stdin ? stdin : fopen(list_path, "rb");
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
        if (strcmp(command, "scan") == 0) {
            result = do_scan((int)count, paths);
        } else if (strcmp(command, "delete-contents") == 0) {
            result = do_delete_contents((int)count, paths);
        } else {
            result = do_delete((int)count, paths);
        }
    }
done:
    free(line);
    for (size_t i = 0; i < count; i++) free(paths[i]);
    free(paths);
    if (!use_stdin) fclose(list);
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
        fprintf(stderr, "  %s hash <path>\n", argv[0]);
        fprintf(stderr, "  %s scan <path1> [path2 ...] | --list <file>\n", argv[0]);
        fprintf(stderr, "  %s copy <src> <dst> | --list <file>\n", argv[0]);
        fprintf(stderr, "  %s move <src> <dst> | --list <file>\n", argv[0]);
        fprintf(stderr, "  %s delete <path1> [path2 ...] | --list <file>\n", argv[0]);
        fprintf(stderr, "  %s delete-contents <dir1> [dir2 ...] | --list <file>\n", argv[0]);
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
    } else if (strcmp(cmd, "hash") == 0) {
        if (argc < 3) return 1;
        return do_hash_cli(argv[2]);
    }
    if (argc == 4 && strcmp(argv[2], "--list") == 0) {
        if (strcmp(cmd, "scan") == 0 || strcmp(cmd, "delete") == 0
                || strcmp(cmd, "delete-contents") == 0) {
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
    } else if (strcmp(cmd, "delete-contents") == 0) {
        if (argc < 3) return 1;
        return do_delete_contents(argc - 2, argv + 2);
    } else {
        fprintf(stderr, "Unknown command: %s\n", cmd);
        return 1;
    }
}
