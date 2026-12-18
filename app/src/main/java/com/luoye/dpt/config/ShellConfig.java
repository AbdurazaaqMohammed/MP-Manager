package com.luoye.dpt.config;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Runtime configuration that the shell reads from assets/d_shell_data_001.
 *
 * @author luoyesiqiu
 */
public class ShellConfig {
    private static final ShellConfig INSTANCE = new ShellConfig();
    private String applicationName;
    private String appComponentFactoryName;
    private String shellPackageName;
    private String appPackageName;
    private String appSignSha256;
    private String dexSign;
    private String junkClassName;
    private byte[] insnsCryptKey;
    private int riskCheckFlags;

    private ShellConfig() {
    }

    public String getShellPackageName() {
        return shellPackageName;
    }

    public void setShellPackageName(String shellPackageName) {
        this.shellPackageName = shellPackageName;
    }

    public void init(String shellPackageName) {
        this.shellPackageName = isBlank(shellPackageName)
                ? Const.DEFAULT_SHELL_PACKAGE_NAME : shellPackageName;
        this.signatureConfig = null;
        this.applicationName = null;
        this.appComponentFactoryName = null;
        this.appPackageName = null;
        this.appSignSha256 = null;
        this.dexSign = null;
        this.junkClassName = null;
        this.insnsCryptKey = null;
        this.riskCheckFlags = 0;
    }

    // Kept only so the processor compiles without the desktop signature config.
    public Object signatureConfig;

    public Object getSignatureConfig() {
        return signatureConfig;
    }

    public void setSignatureConfig(Object signatureConfig) {
        this.signatureConfig = signatureConfig;
    }

    public String getSlashShellPackageName() {
        return getShellPackageName().replaceAll("\\.", "/");
    }

    public String getAppComponentFactoryName() {
        return appComponentFactoryName;
    }

    public void setAppComponentFactoryName(String appComponentFactoryName) {
        this.appComponentFactoryName = appComponentFactoryName;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public void setApplicationName(String applicationName) {
        this.applicationName = applicationName;
    }

    public String getAppSignSha256() {
        return appSignSha256;
    }

    public void setAppSignSha256(String appSignSha256) {
        this.appSignSha256 = appSignSha256;
    }

    public String getDexSign() {
        return dexSign;
    }

    public void setDexSign(String dexSign) {
        this.dexSign = dexSign;
    }

    public String getJunkClassName() {
        return junkClassName;
    }

    public void setJunkClassName(String junkClassName) {
        this.junkClassName = junkClassName;
    }

    public byte[] getInsnsCryptKey() {
        return insnsCryptKey;
    }

    public void setInsnsCryptKey(byte[] insnsCryptKey) {
        this.insnsCryptKey = insnsCryptKey;
    }

    public int getRiskCheckFlags() {
        return riskCheckFlags;
    }

    public void setRiskCheckFlags(int riskCheckFlags) {
        this.riskCheckFlags = riskCheckFlags;
    }

    public String getJniSlashClassName() {
        return String.format(Locale.US, "%s/%s",
                getSlashShellPackageName(),
                Const.KEY_JNI_BASE_CLASS_NAME
        );
    }

    public String getJniClassNameSig() {
        return String.format(Locale.US, "L%s;", getJniSlashClassName());
    }

    public static final String AY_KEY_PKG = "app_pkg_name";

    public String getAppPackageName() {
        return appPackageName;
    }

    public void setAppPackageName(String appPackageName) {
        this.appPackageName = appPackageName;
    }

    public String toJson() {
        JSONObject jsonObject = new JSONObject();
        try {
            jsonObject.put("app_name", getApplicationName());
            jsonObject.put("acf_name", getAppComponentFactoryName());
            jsonObject.put("jni_cls_name", getJniSlashClassName());
            if (!isBlank(getAppSignSha256())) {
                jsonObject.put("app_sign_sha256", getAppSignSha256());
            }
            jsonObject.put("dex_sign", getDexSign());
            jsonObject.put("junk_cls_name", getJunkClassName());
            jsonObject.put("risk_check_flags", getRiskCheckFlags());
            jsonObject.put(AY_KEY_PKG, getAppPackageName());
        } catch (Exception ignored) {
        }
        return jsonObject.toString();
    }

    public static ShellConfig getInstance() {
        return INSTANCE;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
