package com.warungka.app.ui.components;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.warungka.app.R;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.data.network.SupabaseDataClient.VideoCommentItem;
import com.warungka.app.utils.SessionManager;

import java.util.List;

/**
 * Reusable BottomSheet for reading and posting video comments (used in both Buyer Feed and Seller Dashboard).
 */
public final class VideoCommentsBottomSheet {

    public interface OnCommentPostedListener {
        void onCommentPosted();
    }

    private VideoCommentsBottomSheet() {}

    public static void show(Context context, String videoId, String titleLabel,
                            OnCommentPostedListener onCommentPosted) {
        SessionManager session = new SessionManager(context);
        BottomSheetDialog sheet = new BottomSheetDialog(context);
        int pad = dp(context, 16);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(context, R.color.surface_white));
        root.setPadding(pad, pad, pad, pad);

        TextView tvTitle = new TextView(context);
        tvTitle.setText("Komentar • " + (TextUtils.isEmpty(titleLabel) ? "Video Karya" : titleLabel));
        tvTitle.setTextSize(16f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(ContextCompat.getColor(context, R.color.charcoal_text));

        ProgressBar progress = new ProgressBar(context);
        progress.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(dp(context, 28), dp(context, 28));
        prLp.gravity = Gravity.CENTER_HORIZONTAL;
        prLp.topMargin = dp(context, 12);
        progress.setLayoutParams(prLp);

        ScrollView scroll = new ScrollView(context);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 260));
        scLp.topMargin = dp(context, 10);
        scroll.setLayoutParams(scLp);

        LinearLayout listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);

        // Input row
        LinearLayout inputRow = new LinearLayout(context);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irLp.topMargin = dp(context, 12);
        inputRow.setLayoutParams(irLp);

        EditText etComment = new EditText(context);
        etComment.setHint("Tulis komentar...");
        etComment.setTextSize(13.5f);
        etComment.setTextColor(ContextCompat.getColor(context, R.color.charcoal_text));
        etComment.setBackgroundResource(R.drawable.bg_pill_input_selector);
        etComment.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10));
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etLp.setMarginEnd(dp(context, 8));
        etComment.setLayoutParams(etLp);

        MaterialButton btnSend = new MaterialButton(context);
        btnSend.setText("Kirim");
        btnSend.setTextColor(Color.WHITE);
        btnSend.setBackgroundTintList(ContextCompat.getColorStateList(context, R.color.emerald_primary));
        btnSend.setCornerRadius(dp(context, 12));

        inputRow.addView(etComment);
        inputRow.addView(btnSend);

        root.addView(tvTitle);
        root.addView(progress);
        root.addView(scroll);
        root.addView(inputRow);
        sheet.setContentView(root);

        Runnable reloadComments = () -> {
            if (SupabaseDataClient.normalizeUuidOrNull(videoId) == null) {
                progress.setVisibility(View.GONE);
                listContainer.removeAllViews();
                TextView empty = new TextView(context);
                empty.setText("Belum ada komentar (video demo lokal).");
                empty.setTextColor(ContextCompat.getColor(context, R.color.gray_muted));
                empty.setTextSize(13f);
                empty.setPadding(0, dp(context, 16), 0, dp(context, 16));
                listContainer.addView(empty);
                return;
            }
            SupabaseDataClient.fetchVideoComments(videoId,
                new SupabaseDataClient.VideoCommentsCallback() {
                    @Override
                    public void onSuccess(List<VideoCommentItem> comments) {
                        if (!sheet.isShowing()) return;
                        progress.setVisibility(View.GONE);
                        listContainer.removeAllViews();
                        if (comments.isEmpty()) {
                            TextView empty = new TextView(context);
                            empty.setText("Belum ada komentar. Jadilah yang pertama!");
                            empty.setTextColor(ContextCompat.getColor(context, R.color.gray_muted));
                            empty.setTextSize(13f);
                            empty.setPadding(0, dp(context, 16), 0, dp(context, 16));
                            listContainer.addView(empty);
                            return;
                        }
                        for (VideoCommentItem c : comments) {
                            LinearLayout item = new LinearLayout(context);
                            item.setOrientation(LinearLayout.VERTICAL);
                            item.setPadding(0, dp(context, 8), 0, dp(context, 8));

                            TextView tvAuthor = new TextView(context);
                            tvAuthor.setText(c.authorName);
                            tvAuthor.setTextSize(12.5f);
                            tvAuthor.setTypeface(tvAuthor.getTypeface(), android.graphics.Typeface.BOLD);
                            tvAuthor.setTextColor(ContextCompat.getColor(context, R.color.charcoal_text));

                            TextView tvBody = new TextView(context);
                            tvBody.setText(c.body);
                            tvBody.setTextSize(13f);
                            tvBody.setTextColor(ContextCompat.getColor(context, R.color.gray_muted));

                            View divider = new View(context);
                            divider.setBackgroundColor(0xFFEEEEEE);
                            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1));
                            dlp.topMargin = dp(context, 8);
                            divider.setLayoutParams(dlp);

                            item.addView(tvAuthor);
                            item.addView(tvBody);
                            item.addView(divider);
                            listContainer.addView(item);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!sheet.isShowing()) return;
                        progress.setVisibility(View.GONE);
                        listContainer.removeAllViews();
                        TextView err = new TextView(context);
                        err.setText(message);
                        err.setTextColor(ContextCompat.getColor(context, R.color.error_red));
                        err.setTextSize(12.5f);
                        listContainer.addView(err);
                    }
                });
        };

        btnSend.setOnClickListener(v -> {
            String body = etComment.getText() != null ? etComment.getText().toString().trim() : "";
            if (body.isEmpty()) return;
            String jwt = session.getSupabaseAccessToken();
            String uid = session.getSupabaseUserId();
            if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(uid)) {
                Toast.makeText(context, "Silakan masuk akun untuk mengirim komentar", Toast.LENGTH_SHORT).show();
                return;
            }
            btnSend.setEnabled(false);
            SupabaseDataClient.postVideoComment(jwt, videoId, uid, session.getUserName(), body, (ok, msg) -> {
                btnSend.setEnabled(true);
                if (ok) {
                    etComment.setText("");
                    reloadComments.run();
                    if (onCommentPosted != null) onCommentPosted.onCommentPosted();
                } else {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
                }
            });
        });

        sheet.show();
        reloadComments.run();
    }

    private static int dp(Context ctx, int value) {
        return (int) (value * ctx.getResources().getDisplayMetrics().density);
    }
}
