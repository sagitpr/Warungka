package com.warungka.app.utils;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Loads the real user avatar picked from the gallery and copies it into app
 * storage so the URI stays readable after a reboot.
 */
public final class AvatarUtils {

    private static final String FILE_NAME = "profile_avatar.jpg";

    private AvatarUtils() {
    }

    public static String persistFromUri(Context context, Uri uri) {
        if (uri == null) return null;
        File target = new File(context.getFilesDir(), FILE_NAME);
        File temp = new File(context.getFilesDir(), FILE_NAME + ".tmp");
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(temp)) {
            if (in == null) return null;
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
            if (target.exists() && !target.delete()) {
                return null;
            }
            return temp.renameTo(target) ? target.getAbsolutePath() : null;
        } catch (IOException | SecurityException e) {
            temp.delete();
            return null;
        }
    }

    public static void display(ImageView view, String avatarPathOrUri) {
        Context context = view.getContext();
        if (TextUtils.isEmpty(avatarPathOrUri)) {
            Glide.with(context)
                    .load(R.drawable.ic_logo_warungka)
                    .circleCrop()
                    .into(view);
            return;
        }
        Object model = avatarPathOrUri.startsWith("content://") || avatarPathOrUri.startsWith("file://")
                ? Uri.parse(avatarPathOrUri)
                : new File(avatarPathOrUri);
        Glide.with(context)
                .load(model)
                .circleCrop()
                .error(R.drawable.ic_logo_warungka)
                .into(view);
    }
}
