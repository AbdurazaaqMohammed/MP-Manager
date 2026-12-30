package com.apk.axml;

import android.util.TypedValue;

import com.apk.axml.aXMLUtils.AXmlResourceParser;
import com.apk.axml.aXMLUtils.AttrValueResolver;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;
import com.apk.axml.aXMLUtils.Utils;
import com.apk.axml.serializableItems.XMLEntry;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/*
 * Created by APK Explorer & Editor <apkeditor@protonmail.com> on Sept. 06, 2025
 */
public class aXMLDecoder {

	/** First line of the editable text form; mirrors a normal XML declaration. */
	private static final String XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"utf-8\"?>";
	/** One indent level, used both for nested elements and for their attributes. */
	private static final String INDENT_UNIT = "\t";
	/** Separator before the root element's namespace declarations, which share its line. */
	private static final String ATTR_INLINE = " ";
	/** Closes a childless element, e.g. {@code android:name="..." />}. */
	private static final String SELF_CLOSING = " />";
	/**
	 * Longest element that keeps all of its attributes on the tag line. Anything
	 * longer is written one attribute per line, which stays readable in an editor
	 * without horizontal scrolling.
	 */
	private static final int MAX_INLINE_TAG_LENGTH = 120;
	/** Namespace URI of framework attributes; only those have a symbolic value table. */
	private static final String ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android";

	/**
	 * Framework attribute id ({@code 0x0101xxxx}) to name, for attributes whose
	 * string-pool name is empty and which are only reachable through the
	 * ResourceMap chunk the parser exposes via {@code getAttributeNameResource}.
	 * Covers the 43 ids in NPVM-protected manifests plus common framework
	 * attributes; names derived from {@code app/src/full/assets/public.xml}
	 * (the framework public table vendored in this repo) with the few newer
	 * ids (foregroundServiceType, requestLegacyExternalStorage, ...) taken
	 * from the platform {@code android.R.attr} values. The ARSCLib framework
	 * table used by feature/diff cannot be reused here: it is loaded from the
	 * device-only {@code /system/framework/framework-res.apk}, is package
	 * private there, and is a heavyweight TableBlock rather than an id lookup.
	 */
	private static final Map<Integer, String> FRAMEWORK_ATTR_NAMES = new HashMap<>();

	/** Reverse of {@link #FRAMEWORK_ATTR_NAMES}, built lazily for the encoder. */
	private static Map<String, Integer> frameworkAttrIdsByName;

	/**
	 * Framework attr id for a bare attribute name (e.g. {@code versionCode}
	 * → {@code 0x0101021B}), or -1 when unknown. Lets the encoder restore
	 * android-namespace resource ids without a live Android context.
	 */
	public static int frameworkAttrId(String name) {
		if (name == null) return -1;
		Map<String, Integer> byName = frameworkAttrIdsByName;
		if (byName == null) {
			byName = new HashMap<>();
			for (Map.Entry<Integer, String> e : FRAMEWORK_ATTR_NAMES.entrySet()) {
				byName.putIfAbsent(e.getValue(), e.getKey());
			}
			frameworkAttrIdsByName = byName;
		}
		Integer id = byName.get(name);
		return id != null ? id : -1;
	}

	/** Adds attribute names from a device framework table. Existing names win. */
	public static synchronized void registerFrameworkAttrs(Map<Integer, String> extra) {
		if (extra == null || extra.isEmpty()) return;
		boolean changed = false;
		for (Map.Entry<Integer, String> e : extra.entrySet()) {
			if (e.getKey() == null || e.getValue() == null || e.getValue().isEmpty()) continue;
			if (!FRAMEWORK_ATTR_NAMES.containsKey(e.getKey())) {
				FRAMEWORK_ATTR_NAMES.put(e.getKey(), e.getValue());
				changed = true;
			}
		}
		if (changed) frameworkAttrIdsByName = null;
	}

	static {
		FRAMEWORK_ATTR_NAMES.put(0x01010000, "theme");
		FRAMEWORK_ATTR_NAMES.put(0x01010001, "label");
		FRAMEWORK_ATTR_NAMES.put(0x01010002, "icon");
		FRAMEWORK_ATTR_NAMES.put(0x01010003, "name");
		FRAMEWORK_ATTR_NAMES.put(0x01010005, "allowClearUserData");
		FRAMEWORK_ATTR_NAMES.put(0x01010006, "permission");
		FRAMEWORK_ATTR_NAMES.put(0x01010009, "protectionLevel");
		FRAMEWORK_ATTR_NAMES.put(0x0101000B, "sharedUserId");
		FRAMEWORK_ATTR_NAMES.put(0x0101000C, "hasCode");
		FRAMEWORK_ATTR_NAMES.put(0x0101000D, "persistent");
		FRAMEWORK_ATTR_NAMES.put(0x0101000E, "enabled");
		FRAMEWORK_ATTR_NAMES.put(0x0101000F, "debuggable");
		FRAMEWORK_ATTR_NAMES.put(0x01010010, "exported");
		FRAMEWORK_ATTR_NAMES.put(0x01010011, "process");
		FRAMEWORK_ATTR_NAMES.put(0x01010012, "taskAffinity");
		FRAMEWORK_ATTR_NAMES.put(0x01010013, "multiprocess");
		FRAMEWORK_ATTR_NAMES.put(0x01010014, "finishOnTaskLaunch");
		FRAMEWORK_ATTR_NAMES.put(0x01010015, "clearTaskOnLaunch");
		FRAMEWORK_ATTR_NAMES.put(0x01010016, "stateNotNeeded");
		FRAMEWORK_ATTR_NAMES.put(0x01010017, "excludeFromRecents");
		FRAMEWORK_ATTR_NAMES.put(0x01010018, "authorities");
		FRAMEWORK_ATTR_NAMES.put(0x0101001B, "grantUriPermissions");
		FRAMEWORK_ATTR_NAMES.put(0x0101001D, "launchMode");
		FRAMEWORK_ATTR_NAMES.put(0x0101001E, "screenOrientation");
		FRAMEWORK_ATTR_NAMES.put(0x0101001F, "configChanges");
		FRAMEWORK_ATTR_NAMES.put(0x01010020, "description");
		FRAMEWORK_ATTR_NAMES.put(0x01010024, "value");
		FRAMEWORK_ATTR_NAMES.put(0x01010025, "resource");
		FRAMEWORK_ATTR_NAMES.put(0x01010026, "mimeType");
		FRAMEWORK_ATTR_NAMES.put(0x01010027, "scheme");
		FRAMEWORK_ATTR_NAMES.put(0x01010028, "host");
		FRAMEWORK_ATTR_NAMES.put(0x0101002C, "pathPattern");
		FRAMEWORK_ATTR_NAMES.put(0x01010030, "colorForeground");
		FRAMEWORK_ATTR_NAMES.put(0x01010031, "colorBackground");
		FRAMEWORK_ATTR_NAMES.put(0x01010054, "windowBackground");
		FRAMEWORK_ATTR_NAMES.put(0x01010056, "windowNoTitle");
		FRAMEWORK_ATTR_NAMES.put(0x01010057, "windowIsFloating");
		FRAMEWORK_ATTR_NAMES.put(0x01010059, "windowContentOverlay");
		FRAMEWORK_ATTR_NAMES.put(0x01010095, "textSize");
		FRAMEWORK_ATTR_NAMES.put(0x01010097, "textStyle");
		FRAMEWORK_ATTR_NAMES.put(0x01010098, "textColor");
		FRAMEWORK_ATTR_NAMES.put(0x01010099, "textColorHighlight");
		FRAMEWORK_ATTR_NAMES.put(0x0101009A, "textColorHint");
		FRAMEWORK_ATTR_NAMES.put(0x0101009B, "textColorLink");
		FRAMEWORK_ATTR_NAMES.put(0x010100AB, "ellipsize");
		FRAMEWORK_ATTR_NAMES.put(0x010100AE, "windowAnimationStyle");
		FRAMEWORK_ATTR_NAMES.put(0x010100AF, "gravity");
		FRAMEWORK_ATTR_NAMES.put(0x010100B3, "layout_gravity");
		FRAMEWORK_ATTR_NAMES.put(0x010100C4, "orientation");
		FRAMEWORK_ATTR_NAMES.put(0x010100D0, "id");
		FRAMEWORK_ATTR_NAMES.put(0x010100D4, "background");
		FRAMEWORK_ATTR_NAMES.put(0x010100D5, "padding");
		FRAMEWORK_ATTR_NAMES.put(0x010100D6, "paddingLeft");
		FRAMEWORK_ATTR_NAMES.put(0x010100D7, "paddingTop");
		FRAMEWORK_ATTR_NAMES.put(0x010100D8, "paddingRight");
		FRAMEWORK_ATTR_NAMES.put(0x010100D9, "paddingBottom");
		FRAMEWORK_ATTR_NAMES.put(0x010100DA, "focusable");
		FRAMEWORK_ATTR_NAMES.put(0x010100DB, "focusableInTouchMode");
		FRAMEWORK_ATTR_NAMES.put(0x010100DC, "visibility");
		FRAMEWORK_ATTR_NAMES.put(0x010100DE, "scrollbars");
		FRAMEWORK_ATTR_NAMES.put(0x010100DF, "fadingEdge");
		FRAMEWORK_ATTR_NAMES.put(0x010100E0, "fadingEdgeLength");
		FRAMEWORK_ATTR_NAMES.put(0x010100E5, "clickable");
		FRAMEWORK_ATTR_NAMES.put(0x010100E6, "longClickable");
		FRAMEWORK_ATTR_NAMES.put(0x010100E8, "drawingCacheQuality");
		FRAMEWORK_ATTR_NAMES.put(0x010100E9, "duplicateParentState");
		FRAMEWORK_ATTR_NAMES.put(0x010100EF, "alwaysDrawnWithCache");
		FRAMEWORK_ATTR_NAMES.put(0x010100F1, "descendantFocusability");
		FRAMEWORK_ATTR_NAMES.put(0x010100F4, "layout_width");
		FRAMEWORK_ATTR_NAMES.put(0x010100F5, "layout_height");
		FRAMEWORK_ATTR_NAMES.put(0x010100F6, "layout_margin");
		FRAMEWORK_ATTR_NAMES.put(0x010100F7, "layout_marginLeft");
		FRAMEWORK_ATTR_NAMES.put(0x010100F8, "layout_marginTop");
		FRAMEWORK_ATTR_NAMES.put(0x010100F9, "layout_marginRight");
		FRAMEWORK_ATTR_NAMES.put(0x010100FA, "layout_marginBottom");
		FRAMEWORK_ATTR_NAMES.put(0x010100FC, "drawSelectorOnTop");
		FRAMEWORK_ATTR_NAMES.put(0x010100FE, "scrollingCache");
		FRAMEWORK_ATTR_NAMES.put(0x01010100, "transcriptMode");
		FRAMEWORK_ATTR_NAMES.put(0x01010101, "cacheColorHint");
		FRAMEWORK_ATTR_NAMES.put(0x01010106, "checked");
		FRAMEWORK_ATTR_NAMES.put(0x01010107, "button");
		FRAMEWORK_ATTR_NAMES.put(0x01010109, "foreground");
		FRAMEWORK_ATTR_NAMES.put(0x0101010A, "measureAllChildren");
		FRAMEWORK_ATTR_NAMES.put(0x01010114, "horizontalSpacing");
		FRAMEWORK_ATTR_NAMES.put(0x01010115, "verticalSpacing");
		FRAMEWORK_ATTR_NAMES.put(0x01010116, "stretchMode");
		FRAMEWORK_ATTR_NAMES.put(0x01010117, "columnWidth");
		FRAMEWORK_ATTR_NAMES.put(0x01010118, "numColumns");
		FRAMEWORK_ATTR_NAMES.put(0x01010119, "src");
		FRAMEWORK_ATTR_NAMES.put(0x0101011E, "adjustViewBounds");
		FRAMEWORK_ATTR_NAMES.put(0x0101011F, "maxWidth");
		FRAMEWORK_ATTR_NAMES.put(0x01010120, "maxHeight");
		FRAMEWORK_ATTR_NAMES.put(0x01010121, "tint");
		FRAMEWORK_ATTR_NAMES.put(0x01010123, "cropToPadding");
		FRAMEWORK_ATTR_NAMES.put(0x01010124, "textOn");
		FRAMEWORK_ATTR_NAMES.put(0x01010125, "textOff");
		FRAMEWORK_ATTR_NAMES.put(0x01010126, "baselineAligned");
		FRAMEWORK_ATTR_NAMES.put(0x01010129, "divider");
		FRAMEWORK_ATTR_NAMES.put(0x0101012A, "dividerHeight");
		FRAMEWORK_ATTR_NAMES.put(0x0101012B, "choiceMode");
		FRAMEWORK_ATTR_NAMES.put(0x01010132, "rowHeight");
		FRAMEWORK_ATTR_NAMES.put(0x0101013F, "minWidth");
		FRAMEWORK_ATTR_NAMES.put(0x01010140, "minHeight");
		FRAMEWORK_ATTR_NAMES.put(0x01010141, "interpolator");
		FRAMEWORK_ATTR_NAMES.put(0x0101014C, "layout_column");
		FRAMEWORK_ATTR_NAMES.put(0x0101014E, "bufferType");
		FRAMEWORK_ATTR_NAMES.put(0x0101014F, "text");
		FRAMEWORK_ATTR_NAMES.put(0x01010150, "hint");
		FRAMEWORK_ATTR_NAMES.put(0x01010151, "textScaleX");
		FRAMEWORK_ATTR_NAMES.put(0x01010153, "maxLines");
		FRAMEWORK_ATTR_NAMES.put(0x01010154, "lines");
		FRAMEWORK_ATTR_NAMES.put(0x01010155, "height");
		FRAMEWORK_ATTR_NAMES.put(0x01010156, "minLines");
		FRAMEWORK_ATTR_NAMES.put(0x01010159, "width");
		FRAMEWORK_ATTR_NAMES.put(0x0101015B, "scrollHorizontally");
		FRAMEWORK_ATTR_NAMES.put(0x0101015C, "password");
		FRAMEWORK_ATTR_NAMES.put(0x0101015D, "singleLine");
		FRAMEWORK_ATTR_NAMES.put(0x01010160, "maxLength");
		FRAMEWORK_ATTR_NAMES.put(0x01010161, "shadowColor");
		FRAMEWORK_ATTR_NAMES.put(0x01010162, "shadowDx");
		FRAMEWORK_ATTR_NAMES.put(0x01010163, "shadowDy");
		FRAMEWORK_ATTR_NAMES.put(0x01010164, "shadowRadius");
		FRAMEWORK_ATTR_NAMES.put(0x01010165, "numeric");
		FRAMEWORK_ATTR_NAMES.put(0x01010167, "phoneNumber");
		FRAMEWORK_ATTR_NAMES.put(0x01010169, "capitalize");
		FRAMEWORK_ATTR_NAMES.put(0x0101016A, "autoText");
		FRAMEWORK_ATTR_NAMES.put(0x0101016B, "editable");
		FRAMEWORK_ATTR_NAMES.put(0x0101016D, "drawableTop");
		FRAMEWORK_ATTR_NAMES.put(0x0101016E, "drawableBottom");
		FRAMEWORK_ATTR_NAMES.put(0x0101016F, "drawableLeft");
		FRAMEWORK_ATTR_NAMES.put(0x01010170, "drawableRight");
		FRAMEWORK_ATTR_NAMES.put(0x01010171, "drawablePadding");
		FRAMEWORK_ATTR_NAMES.put(0x01010181, "layout_weight");
		FRAMEWORK_ATTR_NAMES.put(0x01010182, "layout_toLeftOf");
		FRAMEWORK_ATTR_NAMES.put(0x01010183, "layout_toRightOf");
		FRAMEWORK_ATTR_NAMES.put(0x01010184, "layout_above");
		FRAMEWORK_ATTR_NAMES.put(0x01010185, "layout_below");
		FRAMEWORK_ATTR_NAMES.put(0x01010186, "layout_alignBaseline");
		FRAMEWORK_ATTR_NAMES.put(0x01010187, "layout_alignLeft");
		FRAMEWORK_ATTR_NAMES.put(0x01010188, "layout_alignTop");
		FRAMEWORK_ATTR_NAMES.put(0x01010189, "layout_alignRight");
		FRAMEWORK_ATTR_NAMES.put(0x0101018A, "layout_alignBottom");
		FRAMEWORK_ATTR_NAMES.put(0x0101018B, "layout_alignParentLeft");
		FRAMEWORK_ATTR_NAMES.put(0x0101018C, "layout_alignParentTop");
		FRAMEWORK_ATTR_NAMES.put(0x0101018D, "layout_alignParentRight");
		FRAMEWORK_ATTR_NAMES.put(0x0101018E, "layout_alignParentBottom");
		FRAMEWORK_ATTR_NAMES.put(0x0101018F, "layout_centerInParent");
		FRAMEWORK_ATTR_NAMES.put(0x01010190, "layout_centerHorizontal");
		FRAMEWORK_ATTR_NAMES.put(0x01010191, "layout_centerVertical");
		FRAMEWORK_ATTR_NAMES.put(0x01010198, "duration");
		FRAMEWORK_ATTR_NAMES.put(0x0101019A, "shape");
		FRAMEWORK_ATTR_NAMES.put(0x010101A4, "gradientRadius");
		FRAMEWORK_ATTR_NAMES.put(0x010101BF, "repeatCount");
		FRAMEWORK_ATTR_NAMES.put(0x010101C0, "repeatMode");
		FRAMEWORK_ATTR_NAMES.put(0x010101CD, "animation");
		FRAMEWORK_ATTR_NAMES.put(0x010101E5, "checkable");
		FRAMEWORK_ATTR_NAMES.put(0x01010200, "foregroundGravity");
		FRAMEWORK_ATTR_NAMES.put(0x01010203, "alwaysRetainTaskState");
		FRAMEWORK_ATTR_NAMES.put(0x01010204, "allowTaskReparenting");
		FRAMEWORK_ATTR_NAMES.put(0x0101020C, "minSdkVersion");
		FRAMEWORK_ATTR_NAMES.put(0x0101020D, "windowFullscreen");
		FRAMEWORK_ATTR_NAMES.put(0x01010214, "listDivider");
		FRAMEWORK_ATTR_NAMES.put(0x0101021B, "versionCode");
		FRAMEWORK_ATTR_NAMES.put(0x0101021C, "versionName");
		FRAMEWORK_ATTR_NAMES.put(0x0101021D, "marqueeRepeatLimit");
		FRAMEWORK_ATTR_NAMES.put(0x01010220, "inputType");
		FRAMEWORK_ATTR_NAMES.put(0x01010222, "windowDisablePreview");
		FRAMEWORK_ATTR_NAMES.put(0x01010223, "privateImeOptions");
		FRAMEWORK_ATTR_NAMES.put(0x01010224, "editorExtras");
		FRAMEWORK_ATTR_NAMES.put(0x01010226, "fastScrollEnabled");
		FRAMEWORK_ATTR_NAMES.put(0x0101022B, "windowSoftInputMode");
		FRAMEWORK_ATTR_NAMES.put(0x0101022C, "imeFullscreenBackground");
		FRAMEWORK_ATTR_NAMES.put(0x0101022D, "noHistory");
		FRAMEWORK_ATTR_NAMES.put(0x0101025F, "innerRadius");
		FRAMEWORK_ATTR_NAMES.put(0x01010260, "thickness");
		FRAMEWORK_ATTR_NAMES.put(0x01010261, "sharedUserLabel");
		FRAMEWORK_ATTR_NAMES.put(0x01010264, "imeOptions");
		FRAMEWORK_ATTR_NAMES.put(0x01010270, "targetSdkVersion");
		FRAMEWORK_ATTR_NAMES.put(0x01010271, "maxSdkVersion");
		FRAMEWORK_ATTR_NAMES.put(0x01010272, "testOnly");
		FRAMEWORK_ATTR_NAMES.put(0x01010273, "contentDescription");
		FRAMEWORK_ATTR_NAMES.put(0x01010280, "allowBackup");
		FRAMEWORK_ATTR_NAMES.put(0x010102B7, "installLocation");
		FRAMEWORK_ATTR_NAMES.put(0x010102B8, "vmSafeMode");
		FRAMEWORK_ATTR_NAMES.put(0x010102D3, "hardwareAccelerated");
		FRAMEWORK_ATTR_NAMES.put(0x01010316, "textIsSelectable");
		FRAMEWORK_ATTR_NAMES.put(0x0101031C, "baseline");
		FRAMEWORK_ATTR_NAMES.put(0x0101031F, "alpha");
		FRAMEWORK_ATTR_NAMES.put(0x01010336, "fastScrollThumbDrawable");
		FRAMEWORK_ATTR_NAMES.put(0x0101035A, "largeHeap");
		FRAMEWORK_ATTR_NAMES.put(0x0101036A, "stopWithTask");
		FRAMEWORK_ATTR_NAMES.put(0x0101037B, "layout_row");
		FRAMEWORK_ATTR_NAMES.put(0x0101037C, "layout_rowSpan");
		FRAMEWORK_ATTR_NAMES.put(0x0101037D, "layout_columnSpan");
		FRAMEWORK_ATTR_NAMES.put(0x01010380, "accessibilityEventTypes");
		FRAMEWORK_ATTR_NAMES.put(0x01010382, "accessibilityFeedbackType");
		FRAMEWORK_ATTR_NAMES.put(0x01010384, "accessibilityFlags");
		FRAMEWORK_ATTR_NAMES.put(0x01010392, "drawableStart");
		FRAMEWORK_ATTR_NAMES.put(0x01010393, "drawableEnd");
		FRAMEWORK_ATTR_NAMES.put(0x010103A5, "requiresFadingEdge");
		FRAMEWORK_ATTR_NAMES.put(0x010103AA, "importantForAccessibility");
		FRAMEWORK_ATTR_NAMES.put(0x010103AC, "fontFamily");
		FRAMEWORK_ATTR_NAMES.put(0x010103AF, "supportsRtl");
		FRAMEWORK_ATTR_NAMES.put(0x010103B0, "textDirection");
		FRAMEWORK_ATTR_NAMES.put(0x010103B1, "textAlignment");
		FRAMEWORK_ATTR_NAMES.put(0x010103B2, "layoutDirection");
		FRAMEWORK_ATTR_NAMES.put(0x010103B3, "paddingStart");
		FRAMEWORK_ATTR_NAMES.put(0x010103B4, "paddingEnd");
		FRAMEWORK_ATTR_NAMES.put(0x010103B5, "layout_marginStart");
		FRAMEWORK_ATTR_NAMES.put(0x010103B6, "layout_marginEnd");
		FRAMEWORK_ATTR_NAMES.put(0x010103B7, "layout_toStartOf");
		FRAMEWORK_ATTR_NAMES.put(0x010103B8, "layout_toEndOf");
		FRAMEWORK_ATTR_NAMES.put(0x010103B9, "layout_alignStart");
		FRAMEWORK_ATTR_NAMES.put(0x010103BA, "layout_alignEnd");
		FRAMEWORK_ATTR_NAMES.put(0x010103BB, "layout_alignParentStart");
		FRAMEWORK_ATTR_NAMES.put(0x010103BC, "layout_alignParentEnd");
		FRAMEWORK_ATTR_NAMES.put(0x010103EE, "accessibilityLiveRegion");
		FRAMEWORK_ATTR_NAMES.put(0x010103FA, "translationZ");
		FRAMEWORK_ATTR_NAMES.put(0x010103FB, "tintMode");
		FRAMEWORK_ATTR_NAMES.put(0x01010402, "viewportWidth");
		FRAMEWORK_ATTR_NAMES.put(0x01010403, "viewportHeight");
		FRAMEWORK_ATTR_NAMES.put(0x01010404, "fillColor");
		FRAMEWORK_ATTR_NAMES.put(0x01010405, "pathData");
		FRAMEWORK_ATTR_NAMES.put(0x01010406, "strokeColor");
		FRAMEWORK_ATTR_NAMES.put(0x01010407, "strokeWidth");
		FRAMEWORK_ATTR_NAMES.put(0x01010408, "trimPathStart");
		FRAMEWORK_ATTR_NAMES.put(0x01010409, "trimPathEnd");
		FRAMEWORK_ATTR_NAMES.put(0x0101040A, "trimPathOffset");
		FRAMEWORK_ATTR_NAMES.put(0x0101040B, "strokeLineCap");
		FRAMEWORK_ATTR_NAMES.put(0x0101040C, "strokeLineJoin");
		FRAMEWORK_ATTR_NAMES.put(0x0101040D, "strokeMiterLimit");
		FRAMEWORK_ATTR_NAMES.put(0x01010429, "colorControlNormal");
		FRAMEWORK_ATTR_NAMES.put(0x0101042A, "colorControlActivated");
		FRAMEWORK_ATTR_NAMES.put(0x0101042B, "colorButtonNormal");
		FRAMEWORK_ATTR_NAMES.put(0x0101042C, "colorControlHighlight");
		FRAMEWORK_ATTR_NAMES.put(0x01010433, "colorPrimary");
		FRAMEWORK_ATTR_NAMES.put(0x01010434, "colorPrimaryDark");
		FRAMEWORK_ATTR_NAMES.put(0x01010435, "colorAccent");
		FRAMEWORK_ATTR_NAMES.put(0x01010440, "elevation");
		FRAMEWORK_ATTR_NAMES.put(0x01010445, "documentLaunchMode");
		FRAMEWORK_ATTR_NAMES.put(0x01010447, "autoRemoveFromRecents");
		FRAMEWORK_ATTR_NAMES.put(0x01010448, "stateListAnimator");
		FRAMEWORK_ATTR_NAMES.put(0x01010458, "layout_rowWeight");
		FRAMEWORK_ATTR_NAMES.put(0x01010459, "layout_columnWeight");
		FRAMEWORK_ATTR_NAMES.put(0x0101046B, "backgroundTint");
		FRAMEWORK_ATTR_NAMES.put(0x0101046C, "backgroundTintMode");
		FRAMEWORK_ATTR_NAMES.put(0x0101049B, "calendarTextColor");
		FRAMEWORK_ATTR_NAMES.put(0x010104D1, "accessibilityTraversalBefore");
		FRAMEWORK_ATTR_NAMES.put(0x010104D2, "accessibilityTraversalAfter");
		FRAMEWORK_ATTR_NAMES.put(0x010104E0, "windowLightStatusBar");
		FRAMEWORK_ATTR_NAMES.put(0x010104EA, "extractNativeLibs");
		FRAMEWORK_ATTR_NAMES.put(0x010104EB, "fullBackupContent");
		FRAMEWORK_ATTR_NAMES.put(0x010104EC, "usesCleartextTraffic");
		FRAMEWORK_ATTR_NAMES.put(0x010104EE, "autoVerify");
		FRAMEWORK_ATTR_NAMES.put(0x010104F6, "resizeableActivity");
		FRAMEWORK_ATTR_NAMES.put(0x010104F7, "supportsPictureInPicture");
		FRAMEWORK_ATTR_NAMES.put(0x01010505, "directBootAware");
		FRAMEWORK_ATTR_NAMES.put(0x01010527, "networkSecurityConfig");
		FRAMEWORK_ATTR_NAMES.put(0x0101052C, "roundIcon");
		FRAMEWORK_ATTR_NAMES.put(0x01010532, "font");
		FRAMEWORK_ATTR_NAMES.put(0x01010534, "tooltipText");
		FRAMEWORK_ATTR_NAMES.put(0x0101053D, "paddingHorizontal");
		FRAMEWORK_ATTR_NAMES.put(0x0101053E, "paddingVertical");
		FRAMEWORK_ATTR_NAMES.put(0x01010545, "appCategory");
		FRAMEWORK_ATTR_NAMES.put(0x0101054C, "targetSandboxVersion");
		FRAMEWORK_ATTR_NAMES.put(0x01010550, "fontProviderAuthority");
		FRAMEWORK_ATTR_NAMES.put(0x01010557, "fontProviderPackage");
		FRAMEWORK_ATTR_NAMES.put(0x0101055B, "isFeatureSplit");
		FRAMEWORK_ATTR_NAMES.put(0x0101055D, "fontProviderCerts");
		FRAMEWORK_ATTR_NAMES.put(0x01010569, "showWhenLocked");
		FRAMEWORK_ATTR_NAMES.put(0x0101056A, "turnScreenOn");
		FRAMEWORK_ATTR_NAMES.put(0x01010572, "compileSdkVersion");
		FRAMEWORK_ATTR_NAMES.put(0x01010573, "compileSdkVersionCodename");
		FRAMEWORK_ATTR_NAMES.put(0x01010574, "screenReaderFocusable");
		FRAMEWORK_ATTR_NAMES.put(0x01010576, "versionCodeMajor");
		FRAMEWORK_ATTR_NAMES.put(0x0101057A, "appComponentFactory");
		FRAMEWORK_ATTR_NAMES.put(0x01010581, "outlineSpotShadowColor");
		FRAMEWORK_ATTR_NAMES.put(0x01010583, "maxLongVersionCode");
		FRAMEWORK_ATTR_NAMES.put(0x01010599, "foregroundServiceType");
		FRAMEWORK_ATTR_NAMES.put(0x0101059A, "hasFragileUserData");
		FRAMEWORK_ATTR_NAMES.put(0x0101059E, "useEmbeddedDex");
		FRAMEWORK_ATTR_NAMES.put(0x01010603, "requestLegacyExternalStorage");
		FRAMEWORK_ATTR_NAMES.put(0x0101060E, "crossProfile");
		FRAMEWORK_ATTR_NAMES.put(0x01010614, "preserveLegacyExternalStorage");
		FRAMEWORK_ATTR_NAMES.put(0x01010628, "clipToOutline");
		FRAMEWORK_ATTR_NAMES.put(0x0101063E, "dataExtractionRules");
		FRAMEWORK_ATTR_NAMES.put(0x01010641, "isAccessibilityTool");
		FRAMEWORK_ATTR_NAMES.put(0x01010645, "requestRawExternalStorageAccess");
		FRAMEWORK_ATTR_NAMES.put(0x0101064D, "sharedUserMaxSdkVersion");
		FRAMEWORK_ATTR_NAMES.put(0x0101064E, "requiredSplitTypes");
		FRAMEWORK_ATTR_NAMES.put(0x0101064F, "splitTypes");
		FRAMEWORK_ATTR_NAMES.put(0x0101065B, "localeConfig");
		FRAMEWORK_ATTR_NAMES.put(0x0101066C, "enableOnBackInvokedCallback");
		FRAMEWORK_ATTR_NAMES.put(0x010106AB, "pageSizeCompat");
	}

	private final InputStream inputStream;
	private final List<ResEntry> resourceEntries;
	private final Map<Integer, ResEntry> preindexedById;
	private StringPoolChunk.Encoding poolEncoding = StringPoolChunk.Encoding.UNICODE;

	public aXMLDecoder(InputStream inputStream) {
		this(inputStream, null, null);
	}

	public aXMLDecoder(InputStream inputStream, List<ResEntry> resourceEntries) {
		this(inputStream, resourceEntries, null);
	}

	private aXMLDecoder(InputStream inputStream, List<ResEntry> resourceEntries, Map<Integer, ResEntry> preindexedById) {
		this.inputStream = inputStream;
		this.resourceEntries = resourceEntries;
		this.preindexedById = preindexedById;
	}

	/** Creates a decoder reusing a pre-indexed resource map across multiple files. */
	public static aXMLDecoder withIndexedResources(InputStream inputStream, Map<Integer, ResEntry> resourceById) {
		return new aXMLDecoder(inputStream, null, resourceById);
	}

	public StringPoolChunk.Encoding getPoolEncoding() {
		return poolEncoding;
	}

    public List<XMLEntry> decode() throws XmlPullParserException, IOException {
		byte[] bytes = Utils.toByteArray(inputStream);
		List<XMLEntry> result = new ArrayList<>();
		Deque<OpenElem> stack = new ArrayDeque<>();

		// One lookup per attribute, so index the resource table instead of scanning all of
		// it (~10k entries) for every attribute of every element.
		Map<Integer, ResEntry> byId = preindexedById;
		if (byId == null && resourceEntries != null && !resourceEntries.isEmpty()) {
			byId = new HashMap<>(resourceEntries.size() * 2);
			for (ResEntry e : resourceEntries) byId.putIfAbsent(e.getResourceId(), e);
		}

		// Namespace prefixes are only known once every attribute has been seen, so the root's
		// xmlns entries are inserted after the single pass that reads the document.
		Set<String> usedPrefixes = new LinkedHashSet<>();
		int xmlnsInsertIndex = -1;

		AXmlResourceParser parser = new AXmlResourceParser();
		parser.open(new ByteArrayInputStream(bytes));

		result.add(new XMLEntry(XML_DECLARATION, "", "", ""));

		// NPVM-protected manifests blank some element names to the empty pool
		// string (e.g. the aapt-generated <permission> definition). Android
		// skips unknown elements, so the app still runs — but emitting
		// "< android:name=...>" produces text no XML parser can re-read, which
		// made every save of such a manifest fail in the encoder. Drop the
		// nameless element and its subtree instead.
		int skipDepth = 0;

		while (true) {
			int type = parser.next();
			if (type == XmlPullParser.END_DOCUMENT) break;

		if (type == XmlPullParser.START_TAG) {
			String tag = parser.getName();
			if (skipDepth > 0) { skipDepth++; continue; }
			if (tag == null || tag.isEmpty()) { skipDepth = 1; continue; }
			if (!stack.isEmpty()) Objects.requireNonNull(stack.peek()).hadChildren = true;

			int depth = stack.size();
			String indent = indentFor(depth);

			int attrCount = parser.getAttributeCount();
			List<XMLEntry> attrEntries = new ArrayList<>(Math.max(attrCount, 0));
			List<String> attrTexts = new ArrayList<>(Math.max(attrCount, 0));
			int inlineLength = indent.length() + 1 + tag.length() + 2;
			for (int i = 0; i < attrCount; i++) {
				String prefix = parser.getAttributePrefix(i);
				String name = parser.getAttributeName(i);
				if (name == null || name.isEmpty()) {
					// NPVM-protected manifests leave many attribute names as
					// the empty pool string; the real name is only in the
					// ResourceMap chunk, keyed by framework attr id.
					String mapped = FRAMEWORK_ATTR_NAMES.get(parser.getAttributeNameResource(i));
					if (mapped == null) continue;
					name = mapped;
					if (prefix == null || prefix.isEmpty()) {
						// Resolved through the framework table, so it is an
						// android attribute even when NPVM stripped the
						// namespace index to -1 alongside the empty name.
						prefix = "android";
					}
				}
				String rawValue = getAttributeValue(parser, byId, i, name,
						parser.getAttributeNamespace(i));
				if (rawValue == null) {
					// Bogus string index (e.g. the junk android:tag attribute
					// NPVM injects on every element): skip instead of
					// crashing or emitting a literal "null".
					continue;
				}
				String fullName = (prefix != null && !prefix.isEmpty()) ? prefix + ":" + name : name;
				String value = escapeAttr(rawValue);
				attrEntries.add(new XMLEntry(indentFor(depth + 1) + fullName, "=\"", value, "\""));
				attrTexts.add(fullName + "=\"" + value + "\"");
				inlineLength += 1 + attrTexts.get(attrTexts.size() - 1).length();
				if (prefix != null && !prefix.isEmpty()) usedPrefixes.add(prefix);
			}

			result.add(new XMLEntry(indent + "<" + tag, "", "", ""));
			// Namespace declarations are inserted right after the opening tag entry, before
			// the attributes, so that they stay on the tag line and never end up on the
			// previous line, where the pull parser rejects them.
			if (xmlnsInsertIndex < 0) xmlnsInsertIndex = result.size();
			// The root element always carries the xmlns declarations, so it must stay in
			// the multi-entry form: an inlined root would push them after the tag line.
			if (attrCount > 0 && depth > 0 && inlineLength <= MAX_INLINE_TAG_LENGTH) {
				StringBuilder sb = new StringBuilder(inlineLength).append(indent).append('<').append(tag);
				for (String attr : attrTexts) sb.append(' ').append(attr);
				result.set(result.size() - 1, new XMLEntry(sb.toString(), "", "", ""));
			} else {
				result.addAll(attrEntries);
			}

			int closeIndex = result.size() - 1;
			stack.push(new OpenElem(tag, closeIndex));

		} else if (type == XmlPullParser.END_TAG) {
			if (skipDepth > 0) { skipDepth--; continue; }
			String tag = parser.getName();

			OpenElem open = stack.pop();
			XMLEntry lastItem = result.get(open.closeIndex);

			if (!open.hadChildren) {
				if ("=\"".equals(lastItem.getMiddleTag()))
					result.set(open.closeIndex,
							new XMLEntry(lastItem.getTag(), lastItem.getMiddleTag(), lastItem.getValue(), lastItem.getEndTag() + SELF_CLOSING));
				else
					result.set(open.closeIndex,
							new XMLEntry(lastItem.getTag() + SELF_CLOSING, lastItem.getMiddleTag(), lastItem.getValue(), lastItem.getEndTag()));
			} else {
				if ("=\"".equals(lastItem.getMiddleTag()))
					result.set(open.closeIndex,
							new XMLEntry(lastItem.getTag(), lastItem.getMiddleTag(), lastItem.getValue(), lastItem.getEndTag() + ">"));
				else
					result.set(open.closeIndex,
							new XMLEntry(lastItem.getTag() + ">", lastItem.getMiddleTag(), lastItem.getValue(), lastItem.getEndTag()));
				result.add(new XMLEntry(indentFor(stack.size()) + "</" + tag + ">", "", "", ""));
			}

		} else if (type == XmlPullParser.TEXT) {
			if (skipDepth > 0) continue;
			if (!stack.isEmpty()) Objects.requireNonNull(stack.peek()).hadChildren = true;
			String text = parser.getText();
			if (text != null && !text.isEmpty())
				result.add(new XMLEntry(indentFor(stack.size() + 1) + escapeText(text),"","",""));
		}
		}

		if (xmlnsInsertIndex >= 0) {
			int at = xmlnsInsertIndex;
			List<XMLEntry> nsEntries = new ArrayList<>();
			if (usedPrefixes.contains("android"))
				nsEntries.add(new XMLEntry(ATTR_INLINE + "xmlns:android","=\"","http://schemas.android.com/apk/res/android","\""));
			if (usedPrefixes.contains("tools"))
				nsEntries.add(new XMLEntry(ATTR_INLINE + "xmlns:tools","=\"","http://schemas.android.com/tools","\""));
			for (String p : usedPrefixes) {
				if (p.equals("android") || p.equals("tools")) continue;
				nsEntries.add(new XMLEntry(ATTR_INLINE + "xmlns:" + p,"=\"","http://schemas.android.com/apk/res-auto","\""));
			}
			if (!nsEntries.isEmpty()) {
				// A root with no attributes was closed with '>' by the END_TAG
				// handling above; re-open it so the declarations stay inside the
				// tag instead of producing "<set> xmlns:android=...", which the
				// re-encoding pull parser rejects as an undefined prefix.
				XMLEntry rootOpen = result.get(at - 1);
				if (rootOpen.getTag().endsWith(">")) {
					result.set(at - 1, new XMLEntry(
							rootOpen.getTag().substring(0, rootOpen.getTag().length() - 1),
							rootOpen.getMiddleTag(), rootOpen.getValue(), rootOpen.getEndTag()));
					XMLEntry last = nsEntries.get(nsEntries.size() - 1);
					nsEntries.set(nsEntries.size() - 1, new XMLEntry(
							last.getTag(), last.getMiddleTag(), last.getValue(), last.getEndTag() + ">"));
				}
				result.addAll(at, nsEntries);
			}
		}

		// Must run before parser.close(): close() drops the string block the
		// flag lives in, so checking afterwards always reported UNICODE and
		// re-encoding converted aapt2's UTF-8 pools to UTF-16, growing edited
		// XML files by up to 2x for no reason.
		poolEncoding = parser.isStringPoolUtf8() ? StringPoolChunk.Encoding.UTF8
				: StringPoolChunk.Encoding.UNICODE;
		parser.close();
		return result;
    }

    public String decodeAsString() throws XmlPullParserException, IOException {
		return Utils.decodeAsString(decode());
	}

	private static String getAttributeValue(AXmlResourceParser parser, Map<Integer, ResEntry> byId, int index) {
		return getAttributeValue(parser, byId, index, null, null);
	}

	/**
	 * @param attrName      local attribute name, used to look up a symbolic value
	 *                      table for enums and flag sets (layout_gravity and friends)
	 * @param attrNamespace namespace URI, only the Android framework one qualifies
	 */
	private static String getAttributeValue(AXmlResourceParser parser, Map<Integer, ResEntry> byId, int index,
										   String attrName, String attrNamespace) {
		final int type = parser.getAttributeValueType(index);
		final int data = parser.getAttributeValueData(index);
		final String symbolic = symbolic(attrName, attrNamespace, type, data);

		return switch (type) {
            case TypedValue.TYPE_STRING -> parser.getAttributeValue(index);
            case TypedValue.TYPE_REFERENCE -> {
                ResEntry e = byId == null ? null : byId.get(data);
                if (e != null) {
                    yield e.getName() != null ? e.getName() : e.getValue() != null ? e.getValue() : e.getResAttr();
                }
                yield String.format("@%08X", data);
            }
            case TypedValue.TYPE_ATTRIBUTE -> {
                ResEntry e = byId == null ? null : byId.get(data);
                if (e != null) {
                    yield e.getName() != null && e.getName().length() > 1 ? "?" + e.getName().substring(1) : e.getValue() != null ? e.getValue() : String.format("?%08X", data);
                }
                yield String.format("?%08X", data);
            }
            case TypedValue.TYPE_INT_BOOLEAN -> Boolean.toString(data != 0);
            case TypedValue.TYPE_INT_HEX -> symbolic != null ? symbolic : String.format("0x%08X", data);
            case TypedValue.TYPE_INT_DEC -> symbolic != null ? symbolic : Integer.toString(data);
            case TypedValue.TYPE_DIMENSION ->
                    trimTrailingZero(complexToFloat(data)) + DIMENSION_UNITS[data & TypedValue.COMPLEX_UNIT_MASK];
            case TypedValue.TYPE_FRACTION ->
                    trimTrailingZero(complexToFloat(data)) + FRACTION_UNITS[data & TypedValue.COMPLEX_UNIT_MASK];
            case TypedValue.TYPE_FLOAT -> trimTrailingZero(Float.intBitsToFloat(data));
            case TypedValue.TYPE_INT_COLOR_ARGB8 -> String.format("#%08X", data); // AARRGGBB

            case TypedValue.TYPE_INT_COLOR_RGB8 ->
                    String.format("#%06X", data & 0x00FFFFFF); // RRGGBB

            case TypedValue.TYPE_INT_COLOR_ARGB4 ->
                    String.format("#%04X", data & 0x0000FFFF); // ARGB (4 bits each)

            case TypedValue.TYPE_INT_COLOR_RGB4 ->
                    String.format("#%03X", data & 0x00000FFF); // RGB (4 bits each)

            default -> {
                String v = parser.getAttributeValue(index);
                yield v != null ? v : String.format("<0x%X, type 0x%02X>", data, type);
            }
        };
	}

	/**
	 * Symbolic name for an integer attribute whose value set has a table, or null
	 * when it should stay a plain number. Only framework attributes qualify: an
	 * app-defined {@code layout_gravity} in another namespace means nothing here.
	 */
	private static String symbolic(String attrName, String attrNamespace, int type, int data) {
		if (attrName == null) return null;
		if (attrNamespace != null && !attrNamespace.isEmpty()
				&& !ANDROID_NAMESPACE.equals(attrNamespace)) return null;
		if (type != TypedValue.TYPE_INT_HEX && type != TypedValue.TYPE_INT_DEC) return null;
		if (!AttrValueResolver.isKnown(attrName)) return null;
		return AttrValueResolver.resolve(attrName, data);
	}

	private static String indentFor(int depth) {
		if (depth <= 0) return "";
		StringBuilder sb = new StringBuilder(depth * INDENT_UNIT.length());
		for (int i = 0; i < depth; i++) sb.append(INDENT_UNIT);
		return sb.toString();
	}

	private static String escapeText(String s) {
		return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
	}

	private static String escapeAttr(String s) {
		if (s == null) return "";
		return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;");
	}

	private static String trimTrailingZero(float f) {
		float rounded = Math.round(f);
		if (Math.abs(f - rounded) < 0.0005f) {
			return Integer.toString((int) rounded);
		}
		String s = new DecimalFormat("0.####", new DecimalFormatSymbols(Locale.US)).format(f);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	private static float complexToFloat(int complex) {
		return (complex & 0xFFFFFF00) * RADIX_MULTS[(complex>>4)&3];
	}

	private static final float[] RADIX_MULTS = {
			0.00390625f,3.051758E-05f,1.192093E-07f,4.656613E-10f
	};

	private static final String[] DIMENSION_UNITS = {
			"px","dp","sp","pt","in","mm","",""
	};

	private static final String[] FRACTION_UNITS = {
			"%","%p","","","","","",""
	};

	private static class OpenElem {

		final String name;
		final int closeIndex;
		boolean hadChildren = false;

		OpenElem(String name,int closeIndex) {
			this.name = name;
			this.closeIndex = closeIndex;
		}
	}

}
