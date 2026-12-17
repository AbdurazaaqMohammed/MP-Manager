package io.github.abdurazaaqmohammed.feature.apk;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.reandroid.apk.ApkModule;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * One-click APK coexistence / app cloning helper.
 *
 * <p>Rewrites {@code package}, provider {@code android:authorities}, custom permissions,
 * and relative {@code .ClassName} manifest references so a modified APK can be installed
 * alongside the original app without {@code INSTALL_FAILED_CONFLICTING_PROVIDER} or
 * permission collisions.</p>
 */
public final class ApkCoexistenceCloner {

    private static final int ID_TARGET_PACKAGE = 0x01010021;

    public static final class CloneReport {
        @NonNull public final String originalPackage;
        @NonNull public final String clonedPackage;
        public final int updatedAuthorities;
        public final int updatedPermissions;
        public final int expandedComponents;
        public final boolean validStructure;
        @NonNull public final List<String> validationWarnings;

        public CloneReport(@NonNull String originalPackage,
                           @NonNull String clonedPackage,
                           int updatedAuthorities,
                           int updatedPermissions,
                           int expandedComponents,
                           boolean validStructure,
                           @NonNull List<String> validationWarnings) {
            this.originalPackage = originalPackage;
            this.clonedPackage = clonedPackage;
            this.updatedAuthorities = updatedAuthorities;
            this.updatedPermissions = updatedPermissions;
            this.expandedComponents = expandedComponents;
            this.validStructure = validStructure;
            this.validationWarnings = validationWarnings;
        }
    }

    private ApkCoexistenceCloner() {
    }

    @NonNull
    public static CloneReport cloneManifestForCoexistence(@NonNull ApkModule module,
                                                          @NonNull String newPackageId) {
        AndroidManifestBlock manifest = module.getAndroidManifest();
        if (manifest == null) {
            throw new IllegalStateException("APK has no AndroidManifest.xml");
        }
        String trimmedPkg = newPackageId.trim();
        if (!isValidPackageName(trimmedPkg)) {
            throw new IllegalArgumentException("Invalid Android package name: " + newPackageId);
        }

        String oldPkg = manifest.getPackageName();
        if (oldPkg == null || oldPkg.isEmpty()) {
            throw new IllegalStateException("Original manifest has no package name");
        }
        if (oldPkg.equals(trimmedPkg)) {
            throw new IllegalArgumentException(
                    "New package name must differ from the original package: " + trimmedPkg);
        }

        int updatedAuthorities = 0;
        int updatedPermissions = 0;
        int expandedComponents = 0;

        ResXmlElement root = manifest.getManifestElement();
        if (root != null) {
            Iterator<ResXmlElement> rootIt = root.getElements();
            while (rootIt.hasNext()) {
                ResXmlElement child = rootIt.next();
                String tag = child.getName();
                if ("permission".equals(tag) || "uses-permission".equals(tag)
                        || "uses-permission-sdk-23".equals(tag)
                        || "permission-tree".equals(tag) || "permission-group".equals(tag)) {
                    ResXmlAttribute nameAttr = child.searchAttributeByResourceId(AndroidManifestBlock.ID_name);
                    if (nameAttr != null) {
                        String val = nameAttr.getValueAsString();
                        if (val != null && (val.equals(oldPkg) || val.startsWith(oldPkg + "."))) {
                            nameAttr.setValueAsString(trimmedPkg + val.substring(oldPkg.length()));
                            updatedPermissions++;
                        }
                    }
                } else if ("overlay".equals(tag) || "instrumentation".equals(tag)) {
                    ResXmlAttribute targetPkgAttr = findTargetPackageAttr(child);
                    if (targetPkgAttr != null && oldPkg.equals(targetPkgAttr.getValueAsString())) {
                        targetPkgAttr.setValueAsString(trimmedPkg);
                    }
                }
            }

            ResXmlElement app = manifest.getApplicationElement();
            if (app != null) {
                expandedComponents += expandRelativeNameIfNeeded(app, oldPkg);
                Iterator<ResXmlElement> appIt = app.getElements();
                while (appIt.hasNext()) {
                    ResXmlElement comp = appIt.next();
                    expandedComponents += expandRelativeNameIfNeeded(comp, oldPkg);
                    String tag = comp.getName();
                    if ("provider".equals(tag)) {
                        ResXmlAttribute authAttr = comp.searchAttributeByResourceId(AndroidManifestBlock.ID_authorities);
                        if (authAttr != null) {
                            String auth = authAttr.getValueAsString();
                            String rewritten = rewriteAuthorities(auth, oldPkg, trimmedPkg);
                            if (rewritten != null && !rewritten.equals(auth)) {
                                authAttr.setValueAsString(rewritten);
                                updatedAuthorities++;
                            }
                        }
                    }
                    ResXmlAttribute permAttr = comp.searchAttributeByName("permission");
                    if (permAttr != null) {
                        String val = permAttr.getValueAsString();
                        if (val != null && (val.equals(oldPkg) || val.startsWith(oldPkg + "."))) {
                            permAttr.setValueAsString(trimmedPkg + val.substring(oldPkg.length()));
                            updatedPermissions++;
                        }
                    }
                }
            }
        }

        manifest.setPackageName(trimmedPkg);
        manifest.refresh();

        List<String> warnings = validateClonedStructure(module, oldPkg, trimmedPkg);
        return new CloneReport(oldPkg, trimmedPkg, updatedAuthorities, updatedPermissions,
                expandedComponents, warnings.isEmpty(), warnings);
    }

    @NonNull
    public static List<String> validateClonedStructure(@NonNull ApkModule module,
                                                       @NonNull String oldPkg,
                                                       @NonNull String newPkg) {
        List<String> warnings = new ArrayList<>();
        AndroidManifestBlock manifest = module.getAndroidManifest();
        if (manifest == null) {
            warnings.add("Missing AndroidManifest.xml");
            return warnings;
        }
        if (!newPkg.equals(manifest.getPackageName())) {
            warnings.add("Manifest package mismatch: " + manifest.getPackageName());
        }
        ResXmlElement root = manifest.getManifestElement();
        if (root != null) {
            for (ResXmlElement overlay : root.listElements("overlay")) {
                ResXmlAttribute targetPkgAttr = findTargetPackageAttr(overlay);
                if (targetPkgAttr != null && oldPkg.equals(targetPkgAttr.getValueAsString())) {
                    warnings.add("Overlay targetPackage still references original package: " + oldPkg);
                    break;
                }
            }
        }
        ResXmlElement app = manifest.getApplicationElement();
        if (app != null) {
            for (ResXmlElement comp : app.listElements("provider")) {
                ResXmlAttribute authAttr = comp.searchAttributeByResourceId(AndroidManifestBlock.ID_authorities);
                if (authAttr != null) {
                    String auth = authAttr.getValueAsString();
                    if (auth != null) {
                        for (String part : auth.split(";")) {
                            String p = part.trim();
                            if (!p.equals(newPkg) && !p.startsWith(newPkg + ".")
                                    && (p.equals(oldPkg) || p.startsWith(oldPkg + "."))) {
                                warnings.add("Provider authority still references original package: " + auth);
                                break;
                            }
                        }
                    }
                }
            }
        }
        return warnings;
    }

    @Nullable
    private static ResXmlAttribute findTargetPackageAttr(@NonNull ResXmlElement element) {
        ResXmlAttribute attr = element.searchAttributeByResourceId(ID_TARGET_PACKAGE);
        return attr != null ? attr : element.searchAttributeByName("targetPackage");
    }

    @Nullable
    public static String rewriteAuthorities(@Nullable String authorities,
                                            @NonNull String oldPkg,
                                            @NonNull String newPkg) {
        if (authorities == null || authorities.isEmpty()) return authorities;
        String[] parts = authorities.split(";");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(';');
            String part = parts[i].trim();
            if (part.equals(oldPkg) || part.startsWith(oldPkg + ".")) {
                sb.append(newPkg).append(part.substring(oldPkg.length()));
            } else {
                sb.append(newPkg).append(".clone.").append(part);
            }
        }
        return sb.toString();
    }

    private static int expandRelativeNameIfNeeded(@NonNull ResXmlElement element, @NonNull String oldPkg) {
        int expanded = 0;
        ResXmlAttribute nameAttr = element.searchAttributeByResourceId(AndroidManifestBlock.ID_name);
        if (nameAttr != null) {
            String name = nameAttr.getValueAsString();
            if (name != null && name.startsWith(".")) {
                nameAttr.setValueAsString(oldPkg + name);
                expanded++;
            }
        }
        ResXmlAttribute targetAttr = element.searchAttributeByName("targetActivity");
        if (targetAttr != null) {
            String target = targetAttr.getValueAsString();
            if (target != null && target.startsWith(".")) {
                targetAttr.setValueAsString(oldPkg + target);
                expanded++;
            }
        }
        return expanded;
    }

    /**
     * Android packaging accepts an ASCII package name of at least two
     * {@code [a-zA-Z][a-zA-Z0-9_]*} segments. This is deliberately stricter
     * than Java identifier rules, which also admit non-ASCII letters/digits,
     * {@code $}, and a leading {@code _} that aapt2/Android can reject.
     */
    public static boolean isValidPackageName(@Nullable String pkg) {
        if (pkg == null || pkg.isEmpty() || !pkg.contains(".")) return false;
        String[] segs = pkg.split("\\.", -1);
        for (String seg : segs) {
            if (seg.isEmpty() || !isAsciiLetter(seg.charAt(0))) {
                return false;
            }
            for (int i = 1; i < seg.length(); i++) {
                char c = seg.charAt(i);
                if (!isAsciiLetter(c) && !isAsciiDigit(c) && c != '_') return false;
            }
        }
        return true;
    }

    private static boolean isAsciiLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
