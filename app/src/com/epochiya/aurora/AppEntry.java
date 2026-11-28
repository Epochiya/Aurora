package com.epochiya.aurora;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One launchable app. TV (leanback) entry points win over phone ones from the same package. */
final class AppEntry {
    final String key;
    final String packageName;
    final ComponentName component;
    final String label;
    final Drawable banner;
    final Drawable icon;
    final boolean system;
    private final boolean leanback;

    private AppEntry(ResolveInfo ri, PackageManager pm, boolean leanback) {
        ActivityInfo ai = ri.activityInfo;
        this.component = new ComponentName(ai.packageName, ai.name);
        this.key = component.flattenToShortString();
        this.packageName = ai.packageName;
        this.label = String.valueOf(ri.loadLabel(pm));
        int bannerRes = ai.banner != 0 ? ai.banner : ai.applicationInfo.banner;
        Drawable sharpBanner = bannerRes == 0 ? null : sharp(pm, ai.applicationInfo, bannerRes);
        this.banner = sharpBanner != null ? sharpBanner : ai.loadBanner(pm);
        Drawable sharpIcon = ri.getIconResource() == 0 ? null : sharp(pm, ai.applicationInfo, ri.getIconResource());
        this.icon = sharpIcon != null ? sharpIcon : ri.loadIcon(pm);
        this.system = (ai.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        this.leanback = leanback;
    }

    /** The highest-density version of an app's artwork, so big cards on a 1080p TV stay crisp. */
    private static Drawable sharp(PackageManager pm, ApplicationInfo app, int res) {
        try {
            return pm.getResourcesForApplication(app).getDrawableForDensity(res, DisplayMetrics.DENSITY_XXXHIGH, null);
        } catch (Exception e) {
            return null;
        }
    }

    Intent launchIntent() {
        return new Intent(Intent.ACTION_MAIN)
                .addCategory(leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    static List<AppEntry> query(Context c) {
        PackageManager pm = c.getPackageManager();
        List<AppEntry> out = new ArrayList<>();
        Set<String> tvPackages = new HashSet<>();
        collect(c, pm, Intent.CATEGORY_LEANBACK_LAUNCHER, out, tvPackages);
        collect(c, pm, Intent.CATEGORY_LAUNCHER, out, tvPackages);
        final Collator collator = Collator.getInstance();
        Collections.sort(out, (a, b) -> collator.compare(a.label, b.label));
        return out;
    }

    private static void collect(Context c, PackageManager pm, String category, List<AppEntry> out, Set<String> tvPackages) {
        boolean leanback = Intent.CATEGORY_LEANBACK_LAUNCHER.equals(category);
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo ri : pm.queryIntentActivities(intent, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName())) continue;
            if (leanback) {
                tvPackages.add(pkg);
            } else if (tvPackages.contains(pkg)) {
                continue;
            }
            out.add(new AppEntry(ri, pm, leanback));
        }
    }
}
