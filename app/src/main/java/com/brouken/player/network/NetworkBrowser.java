package com.brouken.player.network;

import android.app.Activity;
import android.app.Dialog;
import android.app.AlertDialog;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.brouken.player.R;

import java.util.ArrayList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import java.util.List;
import java.util.UUID;

public final class NetworkBrowser {
    public interface Play { void open(Uri uri); }

    private final Activity activity;
    private final Play play;

    public NetworkBrowser(Activity activity, Play play) {
        this.activity = activity;
        this.play = play;
    }

    public void show() {
        List<Server> servers = new ArrayList<>();
        for (String id : Server.ids(activity)) {
            try {
                Server server = Server.load(activity, id);
                servers.add(server);
            } catch (Exception ignored) {}
        }
        Dialog dialog = new Dialog(activity);
        LinearLayout screen = screen(dialog, activity.getString(R.string.network_browser), dialog::dismiss);
        androidx.appcompat.widget.AppCompatButton add = new androidx.appcompat.widget.AppCompatButton(activity);
        add.setText(R.string.network_add);
        add.setAllCaps(false);
        add.setOnClickListener(view -> {
            dialog.dismiss();
            connect(null);
        });
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-2, -2);
        action.gravity = Gravity.END;
        action.setMargins(dp(16), dp(4), dp(20), dp(12));
        screen.addView(add, action);
        list(screen, servers.size(), (row, i) -> {
            Server server = servers.get(i);
            label(row, server.label(), server.name.isEmpty() ? protocol(server) : protocol(server) + "  ?  " + server.address, R.drawable.ic_network_cloud, () -> {
                dialog.dismiss();
                browse(server, new ArrayList<>(), false);
            });
            icon(row, R.drawable.ic_network_edit, R.string.network_edit, () -> {
                dialog.dismiss();
                connect(server);
            });
            icon(row, R.drawable.ic_delete_24dp_, R.string.network_remove, () -> {
                dialog.dismiss();
                remove(server);
            });
        });
        showScreen(dialog);
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private void selectable(View view) {
        android.util.TypedValue attr = new android.util.TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, attr, true);
        view.setBackgroundResource(attr.resourceId);
        view.setFocusable(true);
    }

    private void icon(LinearLayout row, int drawable, int description, Runnable click) {
        ImageButton button = new ImageButton(activity);
        selectable(button);
        button.setImageResource(drawable);
        button.setColorFilter(new TextView(activity).getCurrentTextColor());
        button.setContentDescription(activity.getString(description));
        button.setOnClickListener(v -> click.run());
        row.addView(button, dp(48), dp(48));
    }

    private static String protocol(Server server) {
        final String scheme = server.root.getScheme();
        return "http".equals(scheme) || "https".equals(scheme) ? "WebDAV" : scheme.toUpperCase(java.util.Locale.ROOT);
    }

    private void label(LinearLayout row, String title, String detail, int drawable, Runnable click) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(16), dp(10), dp(10), dp(10));
        TextView text = new TextView(activity);
        text.setText(title);
        text.setTextSize(16);
        text.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        text.setSingleLine();
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.setCompoundDrawablesRelativeWithIntrinsicBounds(drawable, 0, 0, 0);
        text.setCompoundDrawableTintList(text.getTextColors());
        text.setCompoundDrawablePadding(dp(12));
        item.addView(text);
        if (detail != null) {
            TextView sub = new TextView(activity);
            sub.setText(detail);
            sub.setTextSize(12);
            sub.setAlpha(.72f);
            sub.setSingleLine();
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setPaddingRelative(dp(36), dp(4), 0, 0);
            item.addView(sub);
        }
        selectable(item);
        item.setOnClickListener(v -> click.run());
        row.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
    }

    private LinearLayout screen(Dialog dialog, String title, Runnable back) {
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout screen = new LinearLayout(activity);
        screen.setOrientation(LinearLayout.VERTICAL);
        android.util.TypedValue color = new android.util.TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.colorBackground, color, true);
        screen.setBackgroundColor(color.data);
        screen.addView(toolbar(title, back));
        dialog.setContentView(screen);
        return screen;
    }

    private void showScreen(Dialog dialog) {
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    private void header(AlertDialog dialog, String title, Runnable back) {
        dialog.setCustomTitle(toolbar(title, back));
    }

    private LinearLayout toolbar(String title, Runnable back) {
        LinearLayout bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(8), dp(16), dp(8));
        icon(bar, R.drawable.ic_arrow_back_24dp, R.string.button_back, back);
        TextView heading = new TextView(activity);
        heading.setText(title);
        heading.setTextSize(20);
        heading.setMaxLines(2);
        heading.setPadding(dp(8), 0, 0, 0);
        bar.addView(heading);
        return bar;
    }

    private interface Row { void bind(LinearLayout row, int index); }

    private void list(LinearLayout screen, int count, Row bind) {
        ListView list = new ListView(activity);
        list.setItemsCanFocus(true);
        list.setPadding(dp(12), 0, dp(12), dp(12));
        list.setClipToPadding(false);
        list.setDividerHeight(dp(1));
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return count; }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View recycled, ViewGroup parent) {
                LinearLayout row = recycled == null ? new LinearLayout(activity) : (LinearLayout) recycled;
                row.removeAllViews();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, dp(64)));
                bind.bind(row, i);
                return row;
            }
        });
        screen.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private EditText field(LinearLayout form, int hint, int type) {
        EditText field = new EditText(activity);
        field.setSingleLine();
        field.setInputType(type);
        field.setHint(hint);
        form.addView(field);
        return field;
    }

    private void connect(Server existing) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * activity.getResources().getDisplayMetrics().density);
        form.setPadding(pad, 0, pad, 0);
        scroll.addView(form);
        String[] protocols = {"WebDAV", "SMB", "SFTP", "FTP"};
        Spinner types = new Spinner(activity);
        types.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, protocols));
        form.addView(types);
        EditText name = field(form, R.string.network_name, InputType.TYPE_CLASS_TEXT);
        EditText address = field(form, R.string.network_address, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText user = field(form, R.string.network_username, InputType.TYPE_CLASS_TEXT);
        EditText password = field(form, R.string.network_password, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText key = field(form, R.string.network_fingerprint, InputType.TYPE_CLASS_TEXT);
        if (existing != null) {
            name.setText(existing.name);
            address.setText(existing.address);
            user.setText(existing.user);
            password.setText(existing.password);
            key.setText(existing.fingerprint);
            for (int i = 1; i < protocols.length; i++) {
                if (protocols[i].equalsIgnoreCase(existing.root.getScheme())) types.setSelection(i);
            }
        }
        types.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int i, long id) {
                String scheme = i == 0 ? "https" : protocols[i].toLowerCase(java.util.Locale.ROOT);
                address.setHint(scheme + "://server/folder/");
                key.setVisibility(i == 2 ? View.VISIBLE : View.GONE);
            }
        });
        AlertDialog dialog = new AlertDialog.Builder(activity).setView(scroll)
                .setNegativeButton(android.R.string.cancel, (d, w) -> show())
                .setPositiveButton(R.string.network_connect, null).create();
        header(dialog, activity.getString(existing == null ? R.string.network_add : R.string.network_edit),
                () -> { dialog.dismiss(); show(); });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            boolean dav = types.getSelectedItemPosition() == 0;
            String scheme = dav ? "https" : types.getSelectedItem().toString().toLowerCase(java.util.Locale.ROOT);
            String text = address.getText().toString().trim();
            Uri uri = Uri.parse(text.contains("://") ? text : scheme + "://" + text);
            if (uri.getHost() == null || uri.getHost().isEmpty() || uri.getUserInfo() != null
                    || uri.getQuery() != null || uri.getFragment() != null
                    || !(scheme.equals(uri.getScheme()) || dav && "http".equals(uri.getScheme()))) {
                address.setError(activity.getString(R.string.network_address));
                return;
            }
            String fingerprint = !scheme.equals("sftp") ? "" : key.getText().toString().trim();
            if (scheme.equals("sftp") && !fingerprint.matches("SHA256:[A-Za-z0-9+/]{43}")) {
                key.setError(activity.getString(R.string.network_fingerprint));
                return;
            }
            Server server = new Server(existing == null ? UUID.randomUUID().toString() : existing.id, uri.toString(),
                    user.getText().toString(), password.getText().toString(), fingerprint, name.getText().toString());
            dialog.dismiss();
            browse(server, new ArrayList<>(), true);
        });
    }

    private void browse(Server server, List<String> path, boolean save) {
        AlertDialog wait = new AlertDialog.Builder(activity).setTitle(server.label())
                .setMessage(R.string.network_loading).setNegativeButton(android.R.string.cancel, (d, w) -> show()).show();
        wait.setOnCancelListener(d -> show());
        new Thread(() -> {
            try (RemoteFiles files = new RemoteFiles(server, path)) {
                List<RemoteFiles.Entry> entries = files.list();
                activity.runOnUiThread(() -> {
                    if (!visible(wait)) return;
                    wait.dismiss();
                    try {
                        if (save) server.save(activity);
                        folder(server, path, entries);
                    } catch (Exception e) { failure(server, path, save, e); }
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!visible(wait)) return;
                    wait.dismiss();
                    failure(server, path, save, e);
                });
            }
        }, "network-list").start();
    }

    private boolean visible(AlertDialog dialog) {
        return !activity.isDestroyed() && !activity.isFinishing() && dialog.isShowing();
    }

    private void failure(Server server, List<String> path, boolean save, Exception e) {
        String reason = e.getLocalizedMessage();
        if (e instanceof javax.net.ssl.SSLHandshakeException) {
            reason = "TLS verification failed. Check the server certificate, hostname and trusted CA.";
        } else if (e instanceof jcifs.smb.SmbAuthException) {
            reason = "SMB login failed. Check the account and share permissions.";
        } else if (e instanceof jcifs.smb.SmbException && String.valueOf(reason).toLowerCase(java.util.Locale.ROOT).contains("negotiat")) {
            reason = "SMB negotiation failed. Enable SMB 2 or 3 on the server.";
        } else if (e instanceof com.jcraft.jsch.JSchException && String.valueOf(reason).toLowerCase(java.util.Locale.ROOT).contains("hostkey")) {
            reason = "SSH host key verification failed. Check the SHA256 fingerprint with the server administrator.";
        }
        new AlertDialog.Builder(activity).setTitle(R.string.network_failed)
                .setMessage(reason).setPositiveButton(R.string.network_retry, (d, w) -> browse(server, path, save))
                .setNegativeButton(android.R.string.cancel, (d, w) -> show())
                .setNeutralButton(R.string.network_edit, (d, w) -> connect(server)).show();
    }

    private void remove(Server server) {
        new AlertDialog.Builder(activity).setTitle(R.string.network_remove).setMessage(server.label())
                .setPositiveButton(R.string.delete_confirmation, (d, w) -> { server.remove(activity); show(); })
                .setNegativeButton(android.R.string.cancel, (d, w) -> show()).show();
    }

    private void folder(Server server, List<String> path, List<RemoteFiles.Entry> entries) {
        Runnable up = () -> {
            if (path.isEmpty()) show();
            else browse(server, new ArrayList<>(path.subList(0, path.size() - 1)), false);
        };
        Dialog dialog = new Dialog(activity);
        dialog.setOnCancelListener(d -> up.run());
        LinearLayout screen = screen(dialog, path.isEmpty() ? server.label() : path.get(path.size() - 1),
                () -> { dialog.dismiss(); up.run(); });
        if (entries.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(R.string.network_empty);
            empty.setGravity(Gravity.CENTER);
            screen.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        } else list(screen, entries.size(), (row, i) -> {
            RemoteFiles.Entry entry = entries.get(i);
            label(row, entry.name, entry.directory || entry.size < 0 ? null : android.text.format.Formatter.formatFileSize(activity, entry.size), entry.directory ? R.drawable.ic_folder_24dp : R.drawable.ic_movie_24dp, () -> {
                dialog.dismiss();
                if (entry.directory) {
                    List<String> next = new ArrayList<>(path);
                    next.add(entry.name);
                    browse(server, next, false);
                } else open(server, path, entry);
            });
        });
        showScreen(dialog);
    }

    private void open(Server server, List<String> path, RemoteFiles.Entry entry) {
        final boolean dav = "http".equals(server.root.getScheme()) || "https".equals(server.root.getScheme());
        if (!dav && entry.size > 0) {
            play.open(NetworkProvider.file(activity, server, path, entry));
            return;
        }
        AlertDialog wait = new AlertDialog.Builder(activity).setTitle(entry.name)
                .setMessage(R.string.network_opening_file).setNegativeButton(android.R.string.cancel,
                        (d, w) -> browse(server, path, false)).show();
        wait.setOnCancelListener(d -> browse(server, path, false));
        new Thread(() -> {
            List<String> filePath = new ArrayList<>(path);
            filePath.add(entry.name);
            final long length;
            try (RemoteFiles files = new RemoteFiles(server, filePath)) {
                length = files.length();
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    if (visible(wait)) {
                        wait.dismiss();
                        failure(server, path, false, error);
                    }
                });
                return;
            }
            final Uri uri = NetworkProvider.file(activity, server, path,
                    new RemoteFiles.Entry(entry.name, false, length > 0 ? length : entry.size));
            activity.runOnUiThread(() -> {
                if (visible(wait)) {
                    wait.dismiss();
                    play.open(uri);
                }
            });
        }, "network-file-size").start();
    }
}
