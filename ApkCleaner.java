package com.chorus.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import java.io.File;

/** Удаляет только APK этого приложения (той же или старой версии) из папки Download. */
final class ApkCleaner {

    private ApkCleaner() {}

    static void run(Activity activity) {
        if (hasAccess(activity)) {
            new Thread(() -> clean(activity)).start();
            return;
        }
        SharedPreferences prefs = activity.getSharedPreferences("cleaner", Activity.MODE_PRIVATE);
        if (prefs.getBoolean("asked", false)) return;
        prefs.edit().putBoolean("asked", true).apply();

        new AlertDialog.Builder(activity)
                .setTitle("Удалить установочный файл?")
                .setMessage("Разрешите доступ к файлам, и Chorus удалит свой APK из загрузок.")
                .setPositiveButton("Разрешить", (dialog, which) -> request(activity))
                .setNegativeButton("Нет", null)
                .show();
    }

    private static boolean hasAccess(Activity activity) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static void request(Activity activity) {
        if (Build.VERSION.SDK_INT >= 30) {
            activity.startActivity(new Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName())));
        } else {
            activity.requestPermissions(
                    new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
    }

    private static void clean(Activity activity) {
        try {
            PackageManager pm = activity.getPackageManager();
            int installed = pm.getPackageInfo(activity.getPackageName(), 0).versionCode;
            File downloads = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            if (scan(activity, downloads, installed, 2)) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "Установочный файл удален", Toast.LENGTH_SHORT).show());
            }
        } catch (PackageManager.NameNotFoundException ignored) {
        }
    }

    private static boolean scan(Activity activity, File dir, int installed, int depth) {
        File[] files = dir.listFiles();
        if (files == null) return false;
        boolean deleted = false;
        for (File file : files) {
            if (file.isDirectory()) {
                if (depth > 0) deleted |= scan(activity, file, installed, depth - 1);
            } else if (file.getName().toLowerCase().endsWith(".apk")) {
                PackageInfo info = activity.getPackageManager()
                        .getPackageArchiveInfo(file.getAbsolutePath(), 0);
                if (info != null
                        && activity.getPackageName().equals(info.packageName)
                        && info.versionCode <= installed) {
                    deleted |= file.delete();
                }
            }
        }
        return deleted;
    }
}
