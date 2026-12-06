#define _GNU_SOURCE
#define _FILE_OFFSET_BITS 64
#include <assert.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

enum Fault { NONE, SHORT_WRITE, READ_EINTR, WRITE_EINTR, READ_ERROR, WRITE_ERROR,
             ZERO_WRITE, EARLY_EOF, SYNC_ERROR, CLOSE_ERROR, CANCEL_READ };
static enum Fault fault;
static int read_calls, write_calls, close_calls, sync_calls;
static ssize_t fault_read(int fd, void *buffer, size_t size);
static ssize_t fault_write(int fd, const void *buffer, size_t size);
static int fault_fsync(int fd);
static int fault_close(int fd);

#define read fault_read
#define write fault_write
#define fsync fault_fsync
#define close fault_close
#define main mpio_main
#include "../../main/cpp/mpio/mpio.c"
#undef main
#undef close
#undef fsync
#undef write
#undef read

static const CopyContext *g_observed_ctx = NULL;
static uint64_t g_observed_limit = 0;

static ssize_t fault_read(int fd, void *buffer, size_t size) {
    int call = ++read_calls;
    if (fault == READ_EINTR && call == 1) { errno = EINTR; return -1; }
    if (fault == READ_ERROR && call == 2) { errno = EIO; return -1; }
    if (fault == EARLY_EOF && call == 2) return 0;
    if (fault == CANCEL_READ && call == 2) g_cancelled = 1;
    return read(fd, buffer, size);
}

static ssize_t fault_write(int fd, const void *buffer, size_t size) {
    int call = ++write_calls;
    if (fault == WRITE_EINTR && call == 1) { errno = EINTR; return -1; }
    if (fault == WRITE_ERROR && call == 2) { errno = ENOSPC; return -1; }
    if (fault == ZERO_WRITE && call == 2) return 0;
    if (fault == SHORT_WRITE && size > 997) size = 997;
    return write(fd, buffer, size);
}

static int fault_fsync(int fd) {
    sync_calls++;
    if (g_observed_ctx && g_observed_limit > 0) {
        assert(g_observed_ctx->done_bytes < g_observed_limit);
    }
    if (fault == SYNC_ERROR) { errno = EIO; return -1; }
    return fsync(fd);
}

static int fault_close(int fd) {
    int result = close(fd);
    if (fault == CLOSE_ERROR && ++close_calls == 1) { errno = EIO; return -1; }
    return result;
}

static void reset(enum Fault next) {
    fault = next;
    read_calls = write_calls = close_calls = sync_calls = 0;
    g_cancelled = 0;
    g_observed_ctx = NULL;
    g_observed_limit = 0;
}

static void same_contents(const char *src, const char *dst) {
    int a = open(src, O_RDONLY), b = open(dst, O_RDONLY);
    assert(a >= 0 && b >= 0);
    char ab[8192], bb[8192];
    ssize_t count;
    do {
        count = read(a, ab, sizeof(ab));
        assert(count >= 0 && read(b, bb, sizeof(bb)) == count);
        assert(memcmp(ab, bb, (size_t)count) == 0);
    } while (count > 0);
    assert(close(a) == 0 && close(b) == 0);
}

int main(int argc, char *argv[]) {
    assert(argc == 2);
    char directory[4096], src[4096], dst[4096], child[4096], nested[4096];
    assert(snprintf(directory, sizeof(directory), "%s/mpio-test-XXXXXX", argv[1]) < (int)sizeof(directory));
    assert(mkdtemp(directory));
    assert(snprintf(src, sizeof(src), "%s/source", directory) < (int)sizeof(src));
    assert(snprintf(dst, sizeof(dst), "%s/destination", directory) < (int)sizeof(dst));
    int fd = open(src, O_WRONLY | O_CREAT | O_EXCL, 0600);
    assert(fd >= 0);
    char *data = malloc(2500123);
    assert(data != NULL);
    for (size_t i = 0; i < 2500123; i++) data[i] = (char)(i * 31 + i / 997);
    assert(write(fd, data, 2500123) == (ssize_t)2500123);
    assert(close(fd) == 0);

    enum Fault successful[] = {NONE, SHORT_WRITE, READ_EINTR, WRITE_EINTR};
    for (size_t i = 0; i < sizeof(successful) / sizeof(successful[0]); i++) {
        reset(successful[i]);
        struct stat st;
        CopyContext ctx = {0};
        assert(stat(src, &st) == 0);
        assert(copy_single_file(src, dst, &st, &ctx) == 0);
        assert(ctx.done_files == 1 && ctx.done_bytes == 2500123);
        same_contents(src, dst);
        assert(unlink(dst) == 0);
    }

    enum Fault failures[] = {READ_ERROR, WRITE_ERROR, ZERO_WRITE, EARLY_EOF, SYNC_ERROR, CLOSE_ERROR, CANCEL_READ};
    for (size_t i = 0; i < sizeof(failures) / sizeof(failures[0]); i++) {
        reset(failures[i]);
        struct stat st;
        CopyContext ctx = {0};
        assert(stat(src, &st) == 0);
        assert(copy_single_file(src, dst, &st, &ctx) == -1);
        assert(ctx.done_files == 0);
        assert(access(dst, F_OK) == -1 && errno == ENOENT);
        assert(stat(src, &st) == 0 && st.st_size == (off_t)2500123);
    }

    reset(NONE);
    assert(do_copy(src, src) == 1); // Must not truncate an alias of the source.
    struct stat st;
    assert(stat(src, &st) == 0 && st.st_size == (off_t)2500123);
    if (link(src, dst) == 0) {
        assert(do_copy(src, dst) == 1);
        same_contents(src, dst);
        assert(unlink(dst) == 0);
    } else {
        assert(errno == EACCES || errno == EPERM);
    }

    assert(snprintf(child, sizeof(child), "%s/tree", directory) < (int)sizeof(child));
    assert(mkdir(child, 0700) == 0);
    assert(snprintf(nested, sizeof(nested), "%s/tree/file", directory) < (int)sizeof(nested));
    if (link(src, nested) != 0) {
        assert(errno == EACCES || errno == EPERM);
        int nfd = open(nested, O_WRONLY | O_CREAT | O_EXCL, 0600);
        assert(nfd >= 0 && write(nfd, data, 2500123) == (ssize_t)2500123 && close(nfd) == 0);
    }
    reset(WRITE_ERROR);
    assert(do_copy(child, dst) == 1); // Failure must travel through the directory walk.
    char copied_child[4096];
    assert(snprintf(copied_child, sizeof(copied_child), "%s/file", dst) < (int)sizeof(copied_child));
    assert(access(copied_child, F_OK) == -1);
    assert(rmdir(dst) == 0);
    reset(NONE);
    assert(do_copy(child, nested) == 1); // Directory into itself.
    assert(unlink(nested) == 0 && rmdir(child) == 0);

    assert(symlink("missing-target", dst) == 0);
    assert(do_copy(dst, child) == 0); // Dangling symlinks are copied, not followed.
    char target[32];
    assert(readlink(child, target, sizeof(target)) == (ssize_t)strlen("missing-target"));
    assert(unlink(child) == 0 && unlink(dst) == 0);
    assert(do_copy(dst, child) == 1); // Missing source cannot report COPY_DONE.

    // Large file (5 MiB + 123 B): done_bytes must never reach file size until fsync/close finish.
    reset(NONE);
    char big_src[4096], big_dst[4096];
    assert(snprintf(big_src, sizeof(big_src), "%s/big.bin", directory) < (int)sizeof(big_src));
    assert(snprintf(big_dst, sizeof(big_dst), "%s/big_copy.bin", directory) < (int)sizeof(big_dst));
    size_t big_size = (5U * 1024U * 1024U) + 123U;
    char *big_buf = malloc(big_size);
    assert(big_buf != NULL);
    for (size_t i = 0; i < big_size; i++) big_buf[i] = (char)((i * 17U) & 0xFFU);
    int bfd = open(big_src, O_WRONLY | O_CREAT | O_EXCL, 0600);
    assert(bfd >= 0 && write(bfd, big_buf, big_size) == (ssize_t)big_size && close(bfd) == 0);
    free(big_buf);
    CopyContext big_ctx = {0};
    struct stat big_st;
    assert(stat(big_src, &big_st) == 0);
    g_observed_ctx = &big_ctx;
    g_observed_limit = big_size;
    assert(copy_single_file(big_src, big_dst, &big_st, &big_ctx) == 0);
    g_observed_ctx = NULL;
    assert(sync_calls == 1);
    assert(big_ctx.done_files == 1 && big_ctx.done_bytes == big_size);
    same_contents(big_src, big_dst);

    // Batch copy (--list) and batch move (--list) across same filesystem.
    char list_file[4096], copy2[4096], moved1[4096], moved2[4096];
    assert(snprintf(list_file, sizeof(list_file), "%s/ops.list", directory) < (int)sizeof(list_file));
    assert(snprintf(copy2, sizeof(copy2), "%s/small_copy", directory) < (int)sizeof(copy2));
    assert(snprintf(moved1, sizeof(moved1), "%s/big_moved.bin", directory) < (int)sizeof(moved1));
    assert(snprintf(moved2, sizeof(moved2), "%s/small_moved", directory) < (int)sizeof(moved2));
    FILE *lf = fopen(list_file, "wb");
    assert(lf != NULL);
    assert(fwrite(src, 1, strlen(src) + 1, lf) == strlen(src) + 1);
    assert(fwrite(copy2, 1, strlen(copy2) + 1, lf) == strlen(copy2) + 1);
    assert(fclose(lf) == 0);
    assert(do_copy_list(list_file) == 0);
    same_contents(src, copy2);

    lf = fopen(list_file, "wb");
    assert(lf != NULL);
    assert(fwrite(big_dst, 1, strlen(big_dst) + 1, lf) == strlen(big_dst) + 1);
    assert(fwrite(moved1, 1, strlen(moved1) + 1, lf) == strlen(moved1) + 1);
    assert(fwrite("1", 1, 2, lf) == 2);
    char bsize_str[32];
    snprintf(bsize_str, sizeof(bsize_str), "%zu", big_size);
    assert(fwrite(bsize_str, 1, strlen(bsize_str) + 1, lf) == strlen(bsize_str) + 1);
    assert(fwrite(copy2, 1, strlen(copy2) + 1, lf) == strlen(copy2) + 1);
    assert(fwrite(moved2, 1, strlen(moved2) + 1, lf) == strlen(moved2) + 1);
    assert(fwrite("1", 1, 2, lf) == 2);
    assert(fwrite("2500123", 1, 8, lf) == 8);
    assert(fclose(lf) == 0);
    assert(do_move_list(list_file) == 0);
    assert(access(big_dst, F_OK) == -1 && access(copy2, F_OK) == -1);
    same_contents(big_src, moved1);
    same_contents(src, moved2);
    assert(unlink(moved1) == 0 && unlink(moved2) == 0 && unlink(big_src) == 0 && unlink(list_file) == 0);
    free(data);

    assert(unlink(src) == 0 && rmdir(directory) == 0);
    puts("mpio native regression tests passed (read/write/sync/close failures, sliding-window flush, cancellation, aliases, batch copy/move, recursion)");
    return 0;
}
