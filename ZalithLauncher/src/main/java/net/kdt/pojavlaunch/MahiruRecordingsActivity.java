package net.kdt.pojavlaunch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

public class MahiruRecordingsActivity extends Activity {
    private LinearLayout list;
    private File recordingsDirectory;

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        recordingsDirectory = new File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "MahiruRecorder");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);
        root.setBackgroundColor(0xFF171923);

        TextView title = new TextView(this);
        title.setText("Mahiru Recorder · Recordings");
        title.setTextSize(20);
        title.setTextColor(0xFFFFFFFF);
        title.setPadding(0, 0, 0, 20);
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("Saved videos are also copied to Movies/MahiruRecorder when Android supports gallery publishing.");
        note.setTextColor(0xFFB8C0CC);
        note.setPadding(0, 0, 0, 16);
        root.addView(note);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Button close = new Button(this);
        close.setText("Close");
        close.setOnClickListener(v -> finish());
        root.addView(close);
        setContentView(root);
        refreshList();
    }

    private void refreshList() {
        list.removeAllViews();
        File[] files = recordingsDirectory.listFiles((dir, name) -> name.toLowerCase().endsWith(".mp4"));
        if (files == null || files.length == 0) {
            TextView empty = new TextView(this);
            empty.setText("No recordings yet. Start a recording from Minecraft → Floating Settings → Game Menu → Debug.");
            empty.setTextColor(0xFFFFFFFF);
            empty.setPadding(8, 24, 8, 24);
            list.addView(empty);
            return;
        }
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        for (File file : files) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(12, 12, 12, 12);
            row.setBackgroundColor(0xFF252B36);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = 12;
            list.addView(row, rowParams);

            TextView name = new TextView(this);
            name.setText(file.getName() + " · " + android.text.format.Formatter.formatFileSize(this, file.length()));
            name.setTextColor(0xFFFFFFFF);
            row.addView(name);

            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.END);
            row.addView(actions);

            Button play = new Button(this);
            play.setText("Play");
            play.setOnClickListener(v -> play(file));
            actions.addView(play);

            Button share = new Button(this);
            share.setText("Share");
            share.setOnClickListener(v -> share(file));
            actions.addView(share);

            Button delete = new Button(this);
            delete.setText("Delete");
            delete.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Delete recording?")
                    .setMessage(file.getName())
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete", (dialog, which) -> {
                        if (file.delete()) Toast.makeText(this, "Recording deleted", Toast.LENGTH_SHORT).show();
                        refreshList();
                    }).show());
            actions.addView(delete);
        }
    }

    private void share(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("video/mp4");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Share recording"));
        } catch (Exception error) {
            Toast.makeText(this, "Unable to share this recording", Toast.LENGTH_LONG).show();
        }
    }

    private void play(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "video/mp4");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception error) {
            Toast.makeText(this, "No video player is available", Toast.LENGTH_LONG).show();
        }
    }
}
