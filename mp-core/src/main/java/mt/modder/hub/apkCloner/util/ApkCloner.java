
/*
 * ApkCloner - based on Android Manifest and resource.arsc package modification
 * Copyright 2025, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */
 
package mt.modder.hub.apkCloner.util;

import android.content.*;
import android.text.TextUtils;

import java.io.*;
import java.util.*;

import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLEncoder;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;

import java.util.regex.*;
import org.xmlpull.v1.*;
import io.github.abdu.domain.apk.ApkCoexistenceCloner;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/* 
 Author @developer-krushna
 Comments by ChatGPT
 */
 
public class ApkCloner {
	// Paths for APK files and temporary directory
	private String outApk; // Path for the output APK
	private String srcApk; // Path for the source APK
	private final ApkClonerCallBack mCallBack; // Callback interface for progress and messages
	private String OldPackageName;
	private String newPackageName;
	private final Context mContext;

    public static String changeEndCharacter(final String text) {
        if (!(TextUtils.isEmpty(text))) {
            char lastChar = text.charAt(text.length() - 1);
            if (Character.isLowerCase(lastChar)) {
                String alphabet = "abcdefghijklmnopqrstuvwxyz";
                int replacementIndex = alphabet.indexOf(Character.toLowerCase(lastChar)) + 1;
                char replacementLetter = alphabet.charAt(replacementIndex % 26);
                return (text.substring(0, (text.length() - 1)) + replacementLetter);
            }
            if (Character.isDigit(lastChar)) {
                int lastDigit = Character.getNumericValue(lastChar);
                int nextDigit = (lastDigit + 1) % 10;
                return (text.substring((0), (text.length() - 1)) + nextDigit);
            }
            if (Character.isUpperCase(lastChar)) {
                String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
                int replacementIndex = alphabet.indexOf(Character.toUpperCase(lastChar)) + 1;
                char replacementLetter = alphabet.charAt(replacementIndex % 26);
                return (text.substring((0), (text.length() - 1)) + replacementLetter);
            }
        }
        return (text);
    }
    public ApkCloner(Context context, ApkClonerCallBack callback) {
		mCallBack = callback; 
		mContext = context;
	}

	// Method to set paths for source APK, output APK, and temporary directory
	public void setPath(String input, String oldpkg, String newPkg) {
		srcApk = input;
		OldPackageName = oldpkg;
		newPackageName = newPkg;
		String out = input.replaceFirst("(?i)\\.apk$", "_clone.apk");
		if (out.equals(input)) out = input + "_clone.apk";
		outApk = out;
	}

	public String getOutApk() {
		return outApk;
	}

	// Main method to process the APK
	public void processApk() throws Exception {
		File outFile = new File(outApk);
		if (!outFile.equals(new File(srcApk))) {
			outFile.delete();
		}
		mCallBack.onMessage("Processing AndroidManifest.xml");
		try (ApkModule module = ApkModule.loadApkFile(new File(srcApk))) {
			module.setLoadDefaultFramework(false);
			if (module.getAndroidManifest() == null) {
				throw new IOException("APK has no AndroidManifest.xml");
			}
			// Reuse the coexistence rewriter: package, provider authorities,
			// custom permissions, and relative component names.
			ApkCoexistenceCloner.CloneReport report =
					ApkCoexistenceCloner.cloneManifestForCoexistence(module, newPackageName);
			TableBlock table = module.getTableBlock();
			if (table != null) {
				for (PackageBlock pkg : table.listPackages()) {
					pkg.setName(newPackageName.trim());
				}
			}
			mCallBack.onMessage("Processing resources.arsc");

			// The clone is unsigned for now; drop stale V1/V2 signature data.
			ZipEntryMap archive = module.getZipEntryMap();
			archive.removeIf(Pattern.compile("(?i)^META-INF/(MANIFEST\\.MF|.*\\.(SF|RSA|DSA|EC))$"));
			archive.remove("stamp-cert-sha256");
			module.setApkSignatureBlock(null);

			String refresh = module.refreshTable();
			if (refresh != null) mCallBack.onMessage(refresh);
			mCallBack.onMessage("Writing APK...");
			module.writeApk(outFile);
			for (String warning : report.validationWarnings()) {
				mCallBack.onMessage("Warning: " + warning);
			}
		}
		ApkZipAlignUtil.ensureInstallable(outFile);
		mCallBack.onProgress(1, 1);
	}

	// Utility method to read all bytes from an InputStream
	public static byte[] readAllBytes(InputStream is) throws IOException {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		byte[] buffer = new byte[2048];
		int len;
		while ((len = is.read(buffer)) > 0)
			bos.write(buffer, 0, len);
		is.close();
		return bos.toByteArray();
	}

	// Method to modify AndroidManifest binary XML data
	public static byte[] getModifiedBinXmlData(InputStream inputStream, Context context, String oldPackageName, String newPackageName)
	throws IOException, XmlPullParserException {
        /*AXMLPrinter axmlPrinter = new AXMLPrinter();
        axmlPrinter.setEnableID2Name(false);
        axmlPrinter.setAttrValueTranslation(false);
        axmlPrinter.setExtractPermissionDescription(false);*/
        String axmlString = new aXMLDecoder(inputStream).decodeAsString(); //axmlPrinter.convertXml(readAllBytes(inputStream));

        // Replace package name
        String replacedPackageString = axmlString.replaceFirst("package=\"" + oldPackageName + "\"", "package=\"" + newPackageName + "\"");

        HashMap<String, String> permissionMap = new HashMap<>();

        // --- SECTION 1: Modify <permission> tags ---
        // This regex finds <permission> tags and extracts the value of the android:name attribute.
        // It then modifies these permission names, prepending the new package name if they start with the old one,
        // or adding it with an underscore otherwise. This also maps the old to new name.
		Matcher permissionMatcher = Pattern.compile("<permission[^>]*?android:name=\"(.*?)\"").matcher(replacedPackageString);
		StringBuilder permissionSB = new StringBuilder(replacedPackageString.length());
		int lastPermissionMatchEnd = 0;

        // Loop through all the <permission> tags
		while (permissionMatcher.find()) {
			// Get the permission name
			String permissionName = permissionMatcher.group(1);
			// Get the start index of the permission name string
			int permissionStart = permissionMatcher.start(1);
			// Get the end index of the permission name string
			int permissionEnd = permissionMatcher.end(1);

			// Append the part of the string before the current <permission> tag
			permissionSB.append(replacedPackageString.substring(lastPermissionMatchEnd, permissionStart));

			// Generate a modified permission name
			String modifiedPermissionName = permissionName.startsWith(oldPackageName) ?
				newPackageName + permissionName.substring(oldPackageName.length()) :
				newPackageName + "_" + permissionName;

			// Append the modified permission name
			permissionSB.append(modifiedPermissionName);
			// Store mapping from old permission to modified permission name for later use
			permissionMap.put(permissionName, modifiedPermissionName);
			// Update last processed index
			lastPermissionMatchEnd = permissionEnd;
		}

        // Append any remaining part of the input string after the last <permission> tag to StringBuilder
		permissionSB.append(replacedPackageString.substring(lastPermissionMatchEnd));
		String modifiedPermissionsString = permissionSB.toString();


         // --- SECTION 2: Modify <uses-permission> tags ---
        // This regex finds <uses-permission> tags and extracts the value of the android:name attribute.
        // It uses the mapping of old to new name generated in previous step to modify permission names
        // It also modifies those that start with old packagename.
		Matcher usesPermissionMatcher = Pattern.compile("<uses-permission[^>]*?android:name=\"(.*?)\"").matcher(modifiedPermissionsString);
		StringBuilder usesPermissionSB = new StringBuilder(modifiedPermissionsString.length());
		int lastUsesPermissionMatchEnd = 0;
		
		// Loop through all <uses-permission> tags
		while (usesPermissionMatcher.find()) {
			String usesPermissionName = usesPermissionMatcher.group(1);
			// Get start index of the uses-permission name
			int usesPermissionStart = usesPermissionMatcher.start(1);
			// Get end index of the uses-permission name
			int usesPermissionEnd = usesPermissionMatcher.end(1);

			// Append the part of the string before the current <uses-permission> tag
			usesPermissionSB.append(modifiedPermissionsString.substring(lastUsesPermissionMatchEnd, usesPermissionStart));

			// Check if it is not an android standard permission
			if (!usesPermissionName.startsWith("android.") && !usesPermissionName.startsWith("com.android.")) {
				// if current permission name exists in map from the <permission> modifications above
				// then apply same mapping.
				if (permissionMap.containsKey(usesPermissionName)) {
					usesPermissionSB.append(permissionMap.get(usesPermissionName));
					// If uses permission starts with old package name, apply new package name with the existing remaining text
				} else if (usesPermissionName.startsWith(oldPackageName)) {
					usesPermissionSB.append(newPackageName);
					usesPermissionSB.append(usesPermissionName.substring(oldPackageName.length()));
					// Otherwise, prepend the new package name with an underscore.
				} else {
					usesPermissionSB.append(newPackageName);
					usesPermissionSB.append("_");
					usesPermissionSB.append(usesPermissionName);
				}
				// If it's an android default permission, preserve the permission name.
			}else{
				usesPermissionSB.append(usesPermissionName);
			}
			// update last index
			lastUsesPermissionMatchEnd = usesPermissionEnd;
		}
        // Append any remaining part of the input string after the last <uses-permission> tag
		usesPermissionSB.append(modifiedPermissionsString.substring(lastUsesPermissionMatchEnd));
		String modifiedUsesPermissionsString = usesPermissionSB.toString();
        
        // Find and modify provider authorities
        // This regex finds <provider> tags and extracts the value of the android:authorities attribute.
        // It then modifies these authorities, prepending the new package name if they start with the old one,
        // or adding it with an underscore otherwise. This is useful for updating authorities during package renaming.
		Matcher providerMatcher = Pattern.compile("<provider[^>]*?android:authorities=\"(.*?)\"").matcher(modifiedUsesPermissionsString);
		StringBuilder providerSB = new StringBuilder();
		int lastProviderMatchEnd = 0;

        // Loop through all the matching provider tags
		while (providerMatcher.find()) {
			// Extract the authorities string. Multiple authorities can be separated by semicolons
			String[] authorities = providerMatcher.group(1).split(";");
			// Get the starting index of the authorities string within the full input string
			int providerStart = providerMatcher.start(1);
			// Get the end index of the authorities string within the full input string
			int providerEnd = providerMatcher.end(1);

			// Append the part of the input string before the current match to the StringBuilder
			providerSB.append(modifiedUsesPermissionsString.substring(lastProviderMatchEnd, providerStart));

			// Iterate over individual authorities
			for (int i = 0; i < authorities.length; i++) {
				String authority = authorities[i];
				// Add semicolon separation for each authorities
				if (i > 0) {
					providerSB.append(";");
				}
				// If authority starts with the old package name, prepend new package name
				// and preserve the remainder of the authority string.
				if (authority.startsWith(oldPackageName)) {
					providerSB.append(newPackageName);
					providerSB.append(authority.substring(oldPackageName.length()));
					// If authority doesn't start with the old package name, add new package name with underscore
				} else {
					providerSB.append(newPackageName);
					providerSB.append("_");
					providerSB.append(authority);
				}
			}
			// Update the last processed index with the end of current authorities.
			lastProviderMatchEnd = providerEnd;
		}
        // Append any remaining part of the input string after the last provider tag to StringBuilder
		providerSB.append(modifiedUsesPermissionsString.substring(lastProviderMatchEnd));
		String modifiedProvidersString =  providerSB.toString();
		

        // Find and modify relative class names
		// This regex finds Android component tags (application, activity, service, receiver, activity-alias)
        // and extracts the relative class name (starting with a dot) specified in the android:name attribute.
        Matcher relativeClassNameMatcher = Pattern.compile("<(?:application|activity|service|receiver|activity-alias)[^>]*?android:name=\"(\\..*?)\"").matcher(modifiedProvidersString);
        StringBuilder relativeClassNameSB = new StringBuilder(modifiedProvidersString.length());
        int lastRelativeClassNameMatchEnd = 0;
		while (relativeClassNameMatcher.find()) {
			int relativeClassNameStart = relativeClassNameMatcher.start(1);

			relativeClassNameSB.append(modifiedProvidersString.substring(lastRelativeClassNameMatchEnd, relativeClassNameStart));
			relativeClassNameSB.append(oldPackageName);
            lastRelativeClassNameMatchEnd = relativeClassNameStart;
        }
        relativeClassNameSB.append(modifiedProvidersString.substring(lastRelativeClassNameMatchEnd));
		String modifiedRelativeClassNameString = relativeClassNameSB.toString();


        // Find and modify activity alias target activity
		// This regex finds <activity-alias> tags and extracts the relative class name (starting with a dot)
        // specified in the android:targetActivity attribute. This is useful for finding aliased activities in Android manifests.
        Matcher activityAliasMatcher = Pattern.compile("<activity-alias[^>]*?android:targetActivity=\"(\\..*?)\"").matcher(modifiedRelativeClassNameString);
        StringBuilder activityAliasSB = new StringBuilder(modifiedRelativeClassNameString.length());
        int lastActivityAliasMatchEnd = 0;
        while (activityAliasMatcher.find()) {
            int activityAliasStart = activityAliasMatcher.start(1);
            activityAliasSB.append(modifiedRelativeClassNameString.substring(lastActivityAliasMatchEnd, activityAliasStart));
			activityAliasSB.append(oldPackageName);
			lastActivityAliasMatchEnd = activityAliasStart;
        }
        activityAliasSB.append(modifiedRelativeClassNameString.substring(lastActivityAliasMatchEnd));

        return new aXMLEncoder().encodeString(activityAliasSB.toString(), context);
        //return new AXMLCompiler().axml2Xml(context, activityAliasSB.toString());
    }
	

	// Callback interface for progress and messages
	public interface ApkClonerCallBack {
		void onProgress(int progress, int total); // Progress update method
		void onMessage(String name); // Message notification method
	}
}
