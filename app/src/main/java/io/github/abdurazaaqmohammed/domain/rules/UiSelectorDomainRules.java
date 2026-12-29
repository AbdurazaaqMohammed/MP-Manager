package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class UiSelectorDomainRules {
    public static final UiSelectorDomainRules defaultInstance = new UiSelectorDomainRules();

    private UiSelectorDomainRules() {}

    public String normalizeAttr(String attr) {
        String key = attr.trim().toLowerCase(Locale.ROOT);
        key = key.replace("-", "").replace("_", "");
        switch (key) {
            case "desc":
            case "description":
            case "contentdescription":
                return "contentdesc";
            case "id":
            case "viewid":
                return "resourceid";
            case "class":
            case "cls":
            case "name":
                return "classname";
            case "pkg":
            case "package":
                return "packagename";
            case "hinttext":
                return "hint";
            case "tooltiptext":
                return "tooltip";
            case "statedesc":
                return "statedescription";
            case "action":
                return "actions";
            case "a11yfocused":
                return "accessibilityfocused";
            case "visibletouser":
                return "visible";
            case "importantforaccessibility":
                return "important";
            case "a11ydatasensitive":
                return "accessibilitydatasensitive";
            default:
                return key;
        }
    }

    public boolean isBooleanAttr(String attr) {
        switch (attr) {
            case "clickable":
            case "longclickable":
            case "checkable":
            case "checked":
            case "selected":
            case "scrollable":
            case "password":
            case "editable":
            case "multiline":
            case "heading":
            case "dismissable":
            case "focusable":
            case "focused":
            case "accessibilityfocused":
            case "enabled":
            case "visible":
            case "important":
            case "contextclickable":
            case "canopenpopup":
            case "contentinvalid":
            case "showinghinttext":
            case "screenreaderfocusable":
            case "textselectable":
            case "textentrykey":
            case "accessibilitydatasensitive":
            case "granularscrollingsupported":
            case "requestinitialaccessibilityfocus":
            case "fieldrequired":
                return true;
            default:
                return false;
        }
    }

    public boolean isNumericAttr(String attr) {
        switch (attr) {
            case "depth":
            case "index":
            case "childcount":
            case "children":
            case "declaredchildcount":
            case "siblingindex":
            case "windowid":
            case "drawingorder":
            case "inputtype":
            case "liveregion":
            case "movementgranularities":
            case "left":
            case "top":
            case "right":
            case "bottom":
            case "width":
            case "height":
            case "area":
            case "centerx":
            case "centery":
            case "maxtextlength":
            case "textselectionstart":
            case "textselectionend":
                return true;
            default:
                return false;
        }
    }

    public long parseLong(String value) {
        if (value == null) return Long.MIN_VALUE;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            try {
                return Math.round(Double.parseDouble(value.trim()));
            } catch (NumberFormatException ignored) {
                return Long.MIN_VALUE;
            }
        }
    }
}
