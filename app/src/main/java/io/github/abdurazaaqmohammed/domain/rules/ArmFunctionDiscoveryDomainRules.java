package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class ArmFunctionDiscoveryDomainRules {
    public static final ArmFunctionDiscoveryDomainRules defaultInstance = new ArmFunctionDiscoveryDomainRules();

    private ArmFunctionDiscoveryDomainRules() {}

    public boolean isArm64Prologue(int i) {
        if (i == 0 || i == -721215457 || (i & (-2097121)) == -736100352
                || (i & (-2097121)) == -738197503 || (i & (-993)) == -698417152
                || ((-67108864) & i) == 335544320 || (i & (-993)) == -702611456) {
            return false;
        }
        return i == -721214657 || (i & (-8388608)) == -1476395008
                || ((-8387585) & i) == -788528129 || ((-2096129) & i) == -1207958530
                || ((-1627389952) & i) == -1879048192 || ((-2031648) & i) == -1442839584
                || (i & (-8388608)) == 1384120320 || (i & (-8388608)) == 310378496
                || (520093696 & i) == 285212672 || (989855744 & i) == 402653184
                || (520093696 & i) == 167772160 || (522190848 & i) == 184549376
                || (i & (-16777216)) == -1862270976
                || (i & (-16777216)) == -788529152;
    }

    public boolean isArm64Epilogue(int i) {
        if (((-4161537) & i) == -1451197443 || (i & (-8387585)) == -788528129
                || (i & (-8387585)) == -784333825 || (i & (-4193312)) == -1451228192
                || ((-2093088) & i) == -134213664) {
            return true;
        }
        return (((-8388608) & i) == -1476395008 && ((i >>> 23) & 3) == 3)
                || (i & (-4193312)) == 1837106144 || i == -721214657
                || i == -721214369 || i == -721214305;
    }

    public int signExtend(int val, int bits) {
        if ((val & (1 << (bits - 1))) != 0) {
            return val | (~((1 << bits) - 1));
        }
        return val;
    }
}
