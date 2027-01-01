#define _GNU_SOURCE
#include <assert.h>
#include <pthread.h>
#include <signal.h>
#include "../../main/cpp/aapt2_jni.c"

static FILE *unrelated;
static int ready_pipe[2];
static int release_pipe[2];

static void *hold_stream(void *unused) {
    (void) unused;
    flockfile(unrelated);
    assert(write(ready_pipe[1], "r", 1) == 1);
    char value;
    assert(read(release_pipe[0], &value, 1) == 1);
    funlockfile(unrelated);
    return NULL;
}

int main(void) {
    unrelated = tmpfile();
    assert(unrelated != NULL);
    assert(pipe(ready_pipe) == 0);
    assert(pipe(release_pipe) == 0);
    pthread_t holder;
    assert(pthread_create(&holder, NULL, hold_stream, NULL) == 0);
    char value;
    assert(read(ready_pipe[0], &value, 1) == 1);
    int output[2];
    assert(pipe(output) == 0);
    pid_t child = fork();
    assert(child >= 0);
    if (child == 0) {
        alarm(3);
        close(output[0]);
        assert(dup2(output[1], STDOUT_FILENO) >= 0);
        assert(dup2(output[1], STDERR_FILENO) >= 0);
        close(output[1]);
        printf("command output\n");
        fprintf(stderr, "command diagnostic\n");
        flush_command_output();
        _exit(0);
    }
    close(output[1]);
    int status;
    assert(waitpid(child, &status, 0) == child);
    assert(write(release_pipe[1], "r", 1) == 1);
    assert(pthread_join(holder, NULL) == 0);
    assert(WIFEXITED(status) && WEXITSTATUS(status) == 0);
    char captured[128] = {0};
    size_t used = 0;
    ssize_t count;
    while ((count = read(output[0], captured + used, sizeof(captured) - used - 1)) > 0) {
        used += (size_t) count;
    }
    assert(strstr(captured, "command output\n") != NULL);
    assert(strstr(captured, "command diagnostic\n") != NULL);
    close(output[0]);
    close(ready_pipe[0]);
    close(ready_pipe[1]);
    close(release_pipe[0]);
    close(release_pipe[1]);
    fclose(unrelated);
    puts("PASS: locked unrelated stream does not block command output");
    return 0;
}
