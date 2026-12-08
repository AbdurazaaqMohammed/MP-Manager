package io.github.abdurazaaqmohammed.feature.system.shell;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SyscallSentinelTest {

    @Test
    public void detectsCriticalKernelAndSystemSyscallPatterns() {
        SyscallSentinel.SentinelReport mod = SyscallSentinel.inspectScript("insmod /data/local/tmp/evil.ko");
        assertTrue(mod.requiresConfirmation());
        assertEquals(SyscallSentinel.Severity.CRITICAL, mod.maxSeverity);
        assertEquals("init_module/delete_module", mod.findings.get(0).syscall);

        SyscallSentinel.SentinelReport sysrq = SyscallSentinel.inspectScript("echo c > /proc/sysrq-trigger");
        assertTrue(sysrq.requiresConfirmation());
        assertEquals(SyscallSentinel.Severity.CRITICAL, sysrq.maxSeverity);

        SyscallSentinel.SentinelReport selinux = SyscallSentinel.inspectScript("setenforce 0");
        assertTrue(selinux.requiresConfirmation());
        assertEquals(SyscallSentinel.Severity.CRITICAL, selinux.maxSeverity);

        SyscallSentinel.SentinelReport ptrace = SyscallSentinel.inspectScript("strace -e ptrace -p 1234");
        assertTrue(ptrace.requiresConfirmation());
        assertEquals(SyscallSentinel.Severity.HIGH, ptrace.maxSeverity);
    }

    @Test
    public void allowsSafeCommandsAndParsesProcSelfStatus() {
        SyscallSentinel.SentinelReport safe = SyscallSentinel.inspectScript("# insmod comment\necho hello\nls -la /sdcard");
        assertFalse(safe.requiresConfirmation());
        assertEquals(SyscallSentinel.Severity.SAFE, safe.maxSeverity);

        SyscallSentinel.SandboxStatus status = SyscallSentinel.parseProcSelfStatus(
                "Name:\tsh\nNoNewPrivs:\t1\nSeccomp:\t2\n");
        assertEquals(2, status.seccompMode);
        assertTrue(status.noNewPrivs);
        assertTrue(status.isSeccompFilterActive());

        String wrapped = SyscallSentinel.wrapSandboxedCommand("echo ok");
        assertTrue(wrapped.contains("ulimit -c 0"));
        assertTrue(wrapped.contains("umask 077"));
        assertTrue(wrapped.endsWith("echo ok"));
    }
}
