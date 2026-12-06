#define _GNU_SOURCE
#define _FILE_OFFSET_BITS 64
#include <assert.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

#define main mpio_main
#include "../../main/cpp/mpio/mpio.c"
#undef main

static int read_token(int fd, char *buf, size_t cap) {
    size_t len = 0;
    for (;;) {
        char ch;
        ssize_t n = read(fd, &ch, 1);
        if (n <= 0) return n == 0 ? 0 : -1;
        if (ch == '\0') {
            buf[len] = '\0';
            return 1;
        }
        assert(len + 1 < cap);
        buf[len++] = ch;
    }
}

static int read_line(int fd, char *buf, size_t cap) {
    size_t len = 0;
    for (;;) {
        char ch;
        ssize_t n = read(fd, &ch, 1);
        if (n <= 0) return -1;
        if (ch == '\n') {
            buf[len] = '\0';
            return 1;
        }
        assert(len + 1 < cap);
        buf[len++] = ch;
    }
}

static void send_cmd(int fd, const char *op, const char *arg) {
    assert(write(fd, op, strlen(op) + 1) == (ssize_t)(strlen(op) + 1));
    if (arg) {
        assert(write(fd, arg, strlen(arg) + 1) == (ssize_t)(strlen(arg) + 1));
    }
}

int main(int argc, char *argv[]) {
    assert(argc == 2);
    char root[4096], empty[4096], sub[4096], reg[4096], weird[4096];
    char link_dir[4096], link_file[4096], broken[4096], loop_a[4096], loop_b[4096];

    assert(snprintf(root, sizeof(root), "%s/mpio-serve-XXXXXX", argv[1]) < (int)sizeof(root));
    assert(mkdtemp(root));
    assert(snprintf(empty, sizeof(empty), "%s/empty_dir", root) < (int)sizeof(empty));
    assert(mkdir(empty, 0750) == 0);
    assert(snprintf(sub, sizeof(sub), "%s/sub_dir", root) < (int)sizeof(sub));
    assert(mkdir(sub, 0755) == 0);
    assert(chmod(sub, 0755) == 0);

    assert(snprintf(reg, sizeof(reg), "%s/data.bin", root) < (int)sizeof(reg));
    int fd = open(reg, O_CREAT | O_WRONLY | O_EXCL, 0640);
    assert(fd >= 0 && write(fd, "hello world", 11) == 11 && close(fd) == 0);
    assert(chmod(reg, 0640) == 0);

    // Filenames containing newlines, tabs, spaces and unit separators must survive NUL framing.
    assert(snprintf(weird, sizeof(weird), "%s/line1\nERR\t99\037weird name", root) < (int)sizeof(weird));
    fd = open(weird, O_CREAT | O_WRONLY | O_EXCL, 0600);
    assert(fd >= 0 && close(fd) == 0);

    assert(snprintf(link_dir, sizeof(link_dir), "%s/link_to_dir", root) < (int)sizeof(link_dir));
    assert(symlink(sub, link_dir) == 0);
    assert(snprintf(link_file, sizeof(link_file), "%s/link_to_file", root) < (int)sizeof(link_file));
    assert(symlink(reg, link_file) == 0);
    assert(snprintf(broken, sizeof(broken), "%s/broken_link", root) < (int)sizeof(broken));
    assert(symlink("/definitely-missing-mpio-target", broken) == 0);
    assert(snprintf(loop_a, sizeof(loop_a), "%s/loop_a", root) < (int)sizeof(loop_a));
    assert(snprintf(loop_b, sizeof(loop_b), "%s/loop_b", root) < (int)sizeof(loop_b));
    assert(symlink(loop_b, loop_a) == 0);
    assert(symlink(loop_a, loop_b) == 0);

    int to_child[2], from_child[2];
    assert(pipe(to_child) == 0 && pipe(from_child) == 0);
    pid_t pid = fork();
    assert(pid >= 0);
    if (pid == 0) {
        assert(dup2(to_child[0], STDIN_FILENO) >= 0);
        assert(dup2(from_child[1], STDOUT_FILENO) >= 0);
        close(to_child[0]);
        close(to_child[1]);
        close(from_child[0]);
        close(from_child[1]);
        char *serve_argv[] = {(char *)"mpio", (char *)"serve", NULL};
        _exit(mpio_main(2, serve_argv));
    }
    close(to_child[0]);
    close(from_child[1]);

    char hdr[128], tok[4096], name[4096];
    assert(read_line(from_child[0], hdr, sizeof(hdr)) == 1);
    assert(strcmp(hdr, "MPIO_SERVE 3") == 0);

    // 1. Empty directory must reply OK immediately (never ERR).
    send_cmd(to_child[1], "L", empty);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strcmp(tok, "OK") == 0);

    // 2. Non-existent directory must reply ERR + errno without breaking stream sync.
    send_cmd(to_child[1], "L", "/definitely-missing-mpio-dir");
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strcmp(tok, "ERR") == 0);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);

    // 3. Root fixture directory: verify entry types, symlink resolution, broken/loop safety, and weird names.
    send_cmd(to_child[1], "L", root);
    int seen_sub = 0, seen_reg = 0, seen_weird = 0, seen_ldir = 0, seen_lfile = 0, seen_broken = 0, seen_loop = 0;
    for (;;) {
        assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
        if (strcmp(tok, "OK") == 0) break;
        assert(tok[0] == 'E' && tok[1] == ' ');
        int is_dir = -1, is_file = -1, is_link = -1;
        unsigned long long size = 0;
        long long mtime = -1;
        char mode[32] = "";
        assert(sscanf(tok, "E %d %d %d %llu %lld %31s",
                      &is_dir, &is_file, &is_link, &size, &mtime, mode) == 6);
        assert(read_token(from_child[0], name, sizeof(name)) == 1);
        if (strcmp(name, "sub_dir") == 0) {
            assert(is_dir == 1 && is_file == 0 && is_link == 0);
            assert(strcmp(mode, "755") == 0);
            seen_sub++;
        } else if (strcmp(name, "data.bin") == 0) {
            assert(is_dir == 0 && is_file == 1 && is_link == 0 && size == 11);
            assert(strcmp(mode, "640") == 0);
            seen_reg++;
        } else if (strcmp(name, "line1\nERR\t99\037weird name") == 0) {
            assert(is_dir == 0 && is_file == 1 && is_link == 0);
            seen_weird++;
        } else if (strcmp(name, "link_to_dir") == 0) {
            assert(is_dir == 1 && is_file == 0 && is_link == 1);
            seen_ldir++;
        } else if (strcmp(name, "link_to_file") == 0) {
            assert(is_dir == 0 && is_file == 1 && is_link == 1 && size == 11);
            seen_lfile++;
        } else if (strcmp(name, "broken_link") == 0) {
            assert(is_dir == 0 && is_file == 1 && is_link == 1 && size == 0);
            seen_broken++;
        } else if (strcmp(name, "loop_a") == 0) {
            assert(is_dir == 0 && is_file == 1 && is_link == 1);
            seen_loop++;
        }
    }
    assert(seen_sub == 1 && seen_reg == 1 && seen_weird == 1);
    assert(seen_ldir == 1 && seen_lfile == 1 && seen_broken == 1 && seen_loop == 1);

    // 4. Stat queries over the same persistent process.
    send_cmd(to_child[1], "S", link_dir);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strncmp(tok, "S 1 1 0 1 ", 10) == 0);

    send_cmd(to_child[1], "S", link_file);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strncmp(tok, "S 1 0 1 1 11 ", 13) == 0);

    // 4b. Single dir size ('D') on root (must sum 11 bytes from data.bin and never follow symlinks).
    send_cmd(to_child[1], "D", "3000");
    assert(write(to_child[1], root, strlen(root) + 1) == (ssize_t)(strlen(root) + 1));
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    {
        int timed_out = -1;
        unsigned long long bytes = 0, files = 0, dirs = 0, hidden = 0, errors = 0;
        assert(sscanf(tok, "D %d %llu %llu %llu %llu %llu",
                      &timed_out, &bytes, &files, &dirs, &hidden, &errors) == 6);
        assert(timed_out == 0 && bytes == 11 && dirs == 3 && errors == 0);
    }

    // Missing dir on 'D' must reply ERR + errno cleanly.
    send_cmd(to_child[1], "D", "1000");
    assert(write(to_child[1], "/definitely-missing-mpio-d", strlen("/definitely-missing-mpio-d") + 1)
           == (ssize_t)(strlen("/definitely-missing-mpio-d") + 1));
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strcmp(tok, "ERR") == 0);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);

    // 4c. Batch dir sizes ('B') across valid, empty, symlink, and missing entries.
    send_cmd(to_child[1], "B", "1500");
    send_cmd(to_child[1], "5000", "4");
    assert(write(to_child[1], root, strlen(root) + 1) == (ssize_t)(strlen(root) + 1));
    assert(write(to_child[1], empty, strlen(empty) + 1) == (ssize_t)(strlen(empty) + 1));
    assert(write(to_child[1], link_dir, strlen(link_dir) + 1) == (ssize_t)(strlen(link_dir) + 1));
    assert(write(to_child[1], "/definitely-missing-mpio-b", strlen("/definitely-missing-mpio-b") + 1)
           == (ssize_t)(strlen("/definitely-missing-mpio-b") + 1));
    for (int expected_idx = 0; expected_idx < 4; expected_idx++) {
        assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
        unsigned long long idx = 999, bytes = 0, files = 0, dirs = 0, hidden = 0, errors = 0;
        int timed_out = -1;
        assert(sscanf(tok, "I %llu %d %llu %llu %llu %llu %llu",
                      &idx, &timed_out, &bytes, &files, &dirs, &hidden, &errors) == 7);
        assert((int)idx == expected_idx);
        if (expected_idx == 0) assert(timed_out == 0 && bytes == 11 && errors == 0);
        if (expected_idx == 1) assert(timed_out == 0 && bytes == 0 && dirs == 1 && errors == 0);
        if (expected_idx == 2) assert(timed_out == 0 && bytes == 0 && files == 0 && dirs == 1 && errors == 0);
        if (expected_idx == 3) assert(errors == 1);
    }
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strcmp(tok, "OK") == 0);

    // 4d. v3 Extended stat ('X')
    send_cmd(to_child[1], "X", reg);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strncmp(tok, "X 1 0 1 0 11 ", 13) == 0);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1); // owner
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1); // group
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1); // link target
    assert(tok[0] == '\0');
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1); // selinux

    // 4e. v3 Single-pass hash ('H') of "hello world"
    send_cmd(to_child[1], "H", reg);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strcmp(tok,
                  "H 0d4a1185 "
                  "5eb63bbbe01eeed093cb22bb8f5acdc3 "
                  "2aae6c35c94fcfb415dbe95f408b9ce91ee846ed "
                  "b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9 "
                  "309ecc489c12d6eb4cc40f50c902f2b4d0ed77ee511a7c7a9bcd3ca86d4cd86f989dd35bc5ff499670da34255b45b0cfd830e81f605dcf7dc5542e93ae9cd76f") == 0);

    // 4f. v3 statvfs ('V')
    send_cmd(to_child[1], "V", root);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    {
        unsigned long long v_tot = 0, v_free = 0, v_avail = 0;
        assert(sscanf(tok, "V %llu %llu %llu", &v_tot, &v_free, &v_avail) == 3);
        assert(v_tot > 0);
    }

    // 4g. v3 mkdir ('M'), touch ('T'), write ('WR'), read ('RD'), symlink ('K'), chmod ('CM'), rename ('R'), find ('F')
    char v3_dir[4096], v3_file[4096], v3_renamed[4096], v3_link[4096];
    assert(snprintf(v3_dir, sizeof(v3_dir), "%s/v3sub/nested", root) < (int)sizeof(v3_dir));
    send_cmd(to_child[1], "M", v3_dir);
    send_cmd(to_child[1], "750", NULL);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "OK") == 0);

    assert(snprintf(v3_file, sizeof(v3_file), "%s/alpha.txt", v3_dir) < (int)sizeof(v3_file));
    send_cmd(to_child[1], "T", v3_file);
    send_cmd(to_child[1], "1700000123000", NULL);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "OK") == 0);

    const char *payload = "SecretNeedle\x00BinaryTail";
    const size_t payload_len = 23;
    send_cmd(to_child[1], "WR", v3_file);
    send_cmd(to_child[1], "23", NULL);
    assert(write(to_child[1], payload, payload_len) == (ssize_t)payload_len);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "OK") == 0);

    // Failed WR must drain all bytes cleanly so the serve stream remains aligned.
    send_cmd(to_child[1], "WR", "/definitely-missing-parent-dir/no/such/file.bin");
    send_cmd(to_child[1], "10", NULL);
    assert(write(to_child[1], "0123456789", 10) == 10);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "ERR") == 0);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);

    // Binary RD read-back must match exact bytes including NUL.
    send_cmd(to_child[1], "RD", v3_file);
    send_cmd(to_child[1], "1024", NULL);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "DATA 23") == 0);
    {
        char rbuf[32];
        size_t got = 0;
        while (got < payload_len) {
            ssize_t r = read(from_child[0], rbuf + got, payload_len - got);
            assert(r > 0);
            got += (size_t)r;
        }
        assert(memcmp(rbuf, payload, payload_len) == 0);
    }

    send_cmd(to_child[1], "CM", v3_file);
    send_cmd(to_child[1], "640", "0");
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "OK") == 0);

    assert(snprintf(v3_renamed, sizeof(v3_renamed), "%s/beta_match.txt", v3_dir) < (int)sizeof(v3_renamed));
    send_cmd(to_child[1], "R", v3_file);
    send_cmd(to_child[1], v3_renamed, NULL);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "OK") == 0);

    assert(snprintf(v3_link, sizeof(v3_link), "%s/v3_sym", v3_dir) < (int)sizeof(v3_link));
    send_cmd(to_child[1], "K", "beta_match.txt");
    send_cmd(to_child[1], v3_link, "1");
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1 && strcmp(tok, "OK") == 0);

    // Find ('F') with wildcard + case-insensitive content grep.
    send_cmd(to_child[1], "F", root);
    send_cmd(to_child[1], "*MATCH*.txt", "9"); // flags: subfolders(1) | wildcard(8)
    send_cmd(to_child[1], "secretneedle", "-1");
    send_cmd(to_child[1], "-1", "100");
    int found_match = 0;
    for (;;) {
        assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
        if (strcmp(tok, "OK") == 0) break;
        assert(tok[0] == 'F' && tok[1] == ' ');
        assert(read_token(from_child[0], name, sizeof(name)) == 1);
        if (strcmp(name, v3_renamed) == 0) found_match++;
    }
    assert(found_match == 1);

    // Cleanup v3 artifacts.
    assert(unlink(v3_link) == 0 && unlink(v3_renamed) == 0);
    assert(rmdir(v3_dir) == 0);
    {
        char v3_parent[4096];
        assert(snprintf(v3_parent, sizeof(v3_parent), "%s/v3sub", root) < (int)sizeof(v3_parent));
        assert(rmdir(v3_parent) == 0);
    }

    // 5. Unknown op + clean quit.
    send_cmd(to_child[1], "Z", NULL);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strcmp(tok, "ERR") == 0);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);

    send_cmd(to_child[1], "Q", NULL);
    assert(read_token(from_child[0], tok, sizeof(tok)) == 1);
    assert(strcmp(tok, "BYE") == 0);

    close(to_child[1]);
    close(from_child[0]);
    int status = 0;
    assert(waitpid(pid, &status, 0) == pid && WIFEXITED(status) && WEXITSTATUS(status) == 0);

    assert(unlink(loop_b) == 0 && unlink(loop_a) == 0);
    assert(unlink(broken) == 0 && unlink(link_file) == 0 && unlink(link_dir) == 0);
    assert(unlink(weird) == 0 && unlink(reg) == 0);
    assert(rmdir(sub) == 0 && rmdir(empty) == 0 && rmdir(root) == 0);

    puts("mpio serve v3 regression passed: empty dir, error recovery, symlinks, ELOOP, weird filenames, stat, dirsize, batch, statx, hash, statvfs, fs ops, find/grep, read/write");
    return 0;
}
