package com.brouken.player.network;

import android.app.Activity;
import android.app.Dialog;
import android.app.AlertDialog;
import android.net.Uri;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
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
import java.util.Locale;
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
        java.util.Map<String, Server> byId = new java.util.HashMap<>();
        for (String id : Server.ids(activity)) {
            try {
                Server server = Server.load(activity, id);
                servers.add(server);
                byId.put(id, server);
            } catch (Exception ignored) {}
        }
        Dialog dialog = new Dialog(activity);
        LinearLayout screen = screen(dialog, activity.getString(R.string.network_browser), dialog::dismiss);
        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPaddingRelative(dp(12), 0, dp(12), dp(16));
        androidx.appcompat.widget.AppCompatButton add = new androidx.appcompat.widget.AppCompatButton(activity);
        add.setText(R.string.network_add);
        add.setAllCaps(false);
        add.setOnClickListener(view -> {
            dialog.dismiss();
            connect(null);
        });
        androidx.appcompat.widget.AppCompatButton discover = new androidx.appcompat.widget.AppCompatButton(activity);
        discover.setText(R.string.network_dlna_discover);
        discover.setAllCaps(false);
        discover.setOnClickListener(view -> discoverDlna(dialog));
        actions.addView(discover, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams addSize = new LinearLayout.LayoutParams(-2, -2);
        addSize.setMarginStart(dp(8));
        actions.addView(add, addSize);
        screen.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        List<Favourites> favourites = Favourites.load(activity);
        favourites.removeIf(item -> item.dlnaItem == null && !byId.containsKey(item.serverId));
        int favouritesCount = favourites.size();
        list(screen, () -> favouritesCount + servers.size(), (row, i) -> {
            if (i < favouritesCount) {
                Favourites item = favourites.get(i);
                Server server = byId.get(item.serverId);
                View link = label(row, item.entry.name, item.dlnaItem != null ? item.dlnaServer.name : server.label(),
                        item.entry.directory ? R.drawable.ic_folder_24dp : R.drawable.ic_movie_24dp,
                        () -> {
                            if (item.dlnaItem != null) openDlnaEntry(dialog, item.dlnaServer, item.dlnaItem, this::show);
                            else openEntry(dialog, server, item.path, item.entry);
                        });
                android.widget.ImageView star = new android.widget.ImageView(activity);
                star.setImageResource(R.drawable.ic_pin_filled_24dp);
                star.setColorFilter(activity.getColor(R.color.rating_amber));
                LinearLayout.LayoutParams starSize = new LinearLayout.LayoutParams(dp(24), dp(24));
                starSize.setMarginEnd(dp(16));
                row.addView(star, starSize);
                link.setOnLongClickListener(view -> {
                    favouriteMenu(dialog, item, this::show);
                    return true;
                });
                return;
            }
            Server server = servers.get(i - favouritesCount);
            View item = label(row, server.label(), server.name.isEmpty() ? protocol(server)
                    : protocol(server) + "  " + server.address, R.drawable.ic_network_cloud, () -> {
                dialog.dismiss();
                browse(server, new ArrayList<>(), false);
            });
            item.setOnLongClickListener(v -> {
                reorder(dialog, server);
                return true;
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

    private void reorder(Dialog browser, Server server) {
        List<String> ids = Server.ids(activity);
        int index = ids.indexOf(server.id);
        if (index < 0 || ids.size() < 2) return;
        List<CharSequence> choices = new ArrayList<>();
        List<Integer> positions = new ArrayList<>();
        if (index > 0) {
            choices.add(activity.getText(R.string.network_move_up));
            positions.add(index - 1);
        }
        if (index < ids.size() - 1) {
            choices.add(activity.getText(R.string.network_move_down));
            positions.add(index + 1);
        }
        if (index > 1) {
            choices.add(activity.getText(R.string.network_move_top));
            positions.add(0);
        }
        new AlertDialog.Builder(activity).setTitle(server.label())
                .setItems(choices.toArray(new CharSequence[0]), (dialog, which) -> {
                    Server.move(activity, server.id, positions.get(which));
                    browser.dismiss();
                    show();
                }).show();
    }

    private void discoverDlna(Dialog browser) {
        AlertDialog wait = new AlertDialog.Builder(activity).setTitle(R.string.network_dlna_discover)
                .setMessage(R.string.network_loading).setNegativeButton(android.R.string.cancel, null).show();
        Thread discovery = new Thread(() -> {
            try {
                List<Dlna.Server> servers = Dlna.discover();
                activity.runOnUiThread(() -> {
                    if (!visible(wait)) return;
                    wait.dismiss();
                    if (servers.isEmpty()) {
                        new AlertDialog.Builder(activity).setMessage(R.string.network_dlna_empty)
                                .setPositiveButton(android.R.string.ok, null).show();
                        return;
                    }
                    browser.dismiss();
                    showDlnaServers(servers);
                });
            } catch (Exception unavailable) {
                activity.runOnUiThread(() -> dlnaFailed(wait));
            }
        }, "dlna-discovery");
        wait.setOnDismissListener(d -> discovery.interrupt());
        discovery.start();
    }

    private void showDlnaServers(List<Dlna.Server> servers) {
        Dialog dialog = new Dialog(activity);
        dialog.setOnCancelListener(d -> show());
        LinearLayout screen = screen(dialog, activity.getString(R.string.network_dlna),
                () -> { dialog.dismiss(); show(); });
        list(screen, servers::size, (row, i) -> {
            Dlna.Server server = servers.get(i);
            label(row, server.name, server.control.host(), R.drawable.ic_network_cloud,
                    () -> browseDlna(dialog, server, "0", server.name, () -> showDlnaServers(servers)));
        });
        showScreen(dialog);
    }

    private void browseDlna(Dialog parent, Dlna.Server server, String id, String title, Runnable back) {
        AlertDialog wait = new AlertDialog.Builder(activity).setTitle(title)
                .setMessage(R.string.network_loading).setNegativeButton(android.R.string.cancel, null).show();
        Thread browser = new Thread(() -> {
            try {
                Dlna.Listing result = Dlna.browse(server, id);
                activity.runOnUiThread(() -> {
                    if (!visible(wait)) return;
                    wait.dismiss();
                    parent.dismiss();
                    showDlnaFolder(server, id, title, back, result);
                });
            } catch (Exception unavailable) {
                activity.runOnUiThread(() -> dlnaFailed(wait));
            }
        }, "dlna-browse");
        wait.setOnDismissListener(d -> browser.interrupt());
        browser.start();
    }

    private void showDlnaFolder(Dlna.Server server, String id, String title, Runnable back,
                                Dlna.Listing result) {
        Dialog dialog = new Dialog(activity);
        dialog.setOnCancelListener(d -> back.run());
        LinearLayout screen = screen(dialog, title, () -> { dialog.dismiss(); back.run(); });
        if (result.partial || result.items.isEmpty()) {
            TextView status = new TextView(activity);
            status.setPadding(dp(20), dp(8), dp(20), dp(8));
            status.setText(result.partial ? R.string.network_search_partial : R.string.network_empty);
            screen.addView(status);
        }
        list(screen, result.items::size, (row, i) -> {
            Dlna.Item item = result.items.get(i);
            View link = label(row, item.name, null, item.folder ? R.drawable.ic_folder_24dp : R.drawable.ic_movie_24dp,
                    () -> openDlnaEntry(dialog, server, item, () -> showDlnaFolder(server, id, title, back, result)));
            link.setOnLongClickListener(view -> {
                favouriteMenu(dialog, new Favourites(server, item), null);
                return true;
            });
        });
        showScreen(dialog);
    }

    private void openDlnaEntry(Dialog dialog, Dlna.Server server, Dlna.Item item, Runnable back) {
        if (item.folder) {
            browseDlna(dialog, server, item.id, item.name, back);
        } else {
            dialog.dismiss();
            play.open(Uri.parse(item.stream.toString()));
        }
    }

    private void dlnaFailed(AlertDialog wait) {
        if (!visible(wait)) return;
        wait.dismiss();
        new AlertDialog.Builder(activity).setMessage(R.string.network_dlna_failed)
                .setPositiveButton(android.R.string.ok, null).show();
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

    private View label(LinearLayout row, String title, String detail, int drawable, Runnable click) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(16), dp(10), dp(10), dp(10));
        TextView text = new TextView(activity);
        text.setText(title);
        text.setTextSize(16);
        text.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        text.setMaxLines(2);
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
            sub.setMaxLines(2);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setPaddingRelative(dp(36), dp(4), 0, 0);
            item.addView(sub);
        }
        selectable(item);
        item.setOnClickListener(v -> click.run());
        row.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        return item;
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
        bar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        return bar;
    }

    private interface Row { void bind(LinearLayout row, int index); }

    private BaseAdapter list(LinearLayout screen, java.util.function.IntSupplier count, Row bind) {
        ListView list = new ListView(activity);
        list.setItemsCanFocus(true);
        list.setPadding(dp(12), 0, dp(12), dp(12));
        list.setClipToPadding(false);
        list.setDividerHeight(dp(1));
        BaseAdapter adapter = new BaseAdapter() {
            public int getCount() { return count.getAsInt(); }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View recycled, ViewGroup parent) {
                LinearLayout row = recycled == null ? new LinearLayout(activity) : (LinearLayout) recycled;
                row.removeAllViews();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(64));
                row.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, -2));
                bind.bind(row, i);
                return row;
            }
        };
        list.setAdapter(adapter);
        screen.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        return adapter;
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
                .setPositiveButton(R.string.delete_confirmation, (d, w) -> {
                    server.remove(activity);
                    Favourites.removeServer(activity, server.id);
                    show();
                })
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
        showFolderEntries(dialog, screen, server, path, entries);
        showScreen(dialog);
    }

    private void showFolderEntries(Dialog dialog, LinearLayout screen, Server server,
                                   List<String> path, List<RemoteFiles.Entry> entries) {
        LinearLayout controls = new LinearLayout(activity);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(dp(16), 0, dp(12), 0);
        screen.addView(controls);
        EditText search = new EditText(activity);
        search.setTextSize(16);
        search.setSingleLine();
        search.setHint(R.string.network_search);
        controls.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        icon(controls, R.drawable.ic_manage_search_24dp, R.string.network_search_subfolders,
                () -> searchSubfolders(dialog, server, path, entries, search.getText().toString().trim()));

        TextView status = new TextView(activity);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(8), dp(8), dp(8), dp(8));
        screen.addView(status);
        List<RemoteFiles.Entry> matches = new ArrayList<>(entries);
        BaseAdapter adapter = list(screen, matches::size, (row, i) ->
                entryRow(row, dialog, server, path, matches.get(i), false));
        updateSearchStatus(status, matches.isEmpty(), R.string.network_empty);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String term = s.toString().trim().toLowerCase(Locale.ROOT);
                matches.clear();
                for (RemoteFiles.Entry entry : entries) {
                    if (entry.name.toLowerCase(Locale.ROOT).contains(term)) matches.add(entry);
                }
                updateSearchStatus(status, matches.isEmpty(),
                        term.isEmpty() ? R.string.network_empty : R.string.home_empty_results);
                adapter.notifyDataSetChanged();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        if (!com.brouken.player.Utils.isTvBox(activity)) screen.setFocusableInTouchMode(true);
    }

    private static void updateSearchStatus(TextView status, boolean visible, int message) {
        status.setText(message);
        status.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private static final class SearchFolder {
        final List<String> path;
        final List<RemoteFiles.Entry> cached;

        SearchFolder(List<String> path, List<RemoteFiles.Entry> cached) {
            this.path = path;
            this.cached = cached;
        }
    }

    private void searchSubfolders(Dialog browser, Server server, List<String> root,
                                  List<RemoteFiles.Entry> entries, String query) {
        if (query.isEmpty()) {
            android.widget.Toast.makeText(activity, R.string.network_search_enter,
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog wait = new AlertDialog.Builder(activity).setTitle(R.string.network_search_subfolders)
                .setMessage(query).setNegativeButton(android.R.string.cancel, null).show();
        Thread search = new Thread(() -> {
            java.util.ArrayDeque<SearchFolder> pending = new java.util.ArrayDeque<>();
            pending.add(new SearchFolder(root, entries));
            List<Favourites> matches = new ArrayList<>();
            long deadline = android.os.SystemClock.elapsedRealtime() + 25_000L;
            String term = query.toLowerCase(Locale.ROOT);
            boolean partial = false;
            int visited = 0;
            while (!pending.isEmpty() && !Thread.currentThread().isInterrupted()) {
                if (visited++ == 25 || android.os.SystemClock.elapsedRealtime() >= deadline) {
                    partial = true;
                    break;
                }
                SearchFolder folder = pending.removeFirst();
                List<RemoteFiles.Entry> children = folder.cached;
                if (children == null) {
                    try (RemoteFiles files = new RemoteFiles(server, folder.path)) {
                        children = files.list();
                    } catch (Exception unavailable) {
                        partial = true;
                        continue;
                    }
                }
                for (RemoteFiles.Entry entry : children) {
                    if (Thread.currentThread().isInterrupted()) return;
                    if (entry.name.toLowerCase(Locale.ROOT).contains(term)) {
                        matches.add(new Favourites(server.id, folder.path, entry));
                        if (matches.size() == 500) break;
                    }
                    if (entry.directory) {
                        if (folder.path.size() - root.size() >= 5 || pending.size() >= 25) {
                            partial = true;
                        } else {
                            List<String> child = new ArrayList<>(folder.path);
                            child.add(entry.name);
                            pending.add(new SearchFolder(child, null));
                        }
                    }
                }
                if (matches.size() == 500) {
                    partial = true;
                    break;
                }
            }
            boolean limited = partial;
            activity.runOnUiThread(() -> {
                if (!visible(wait)) return;
                wait.dismiss();
                browser.dismiss();
                searchResults(server, root, entries, matches, limited);
            });
        }, "network-search");
        wait.setOnDismissListener(d -> search.interrupt());
        search.start();
    }

    private void searchResults(Server server, List<String> root, List<RemoteFiles.Entry> entries,
                               List<Favourites> matches, boolean partial) {
        Dialog dialog = new Dialog(activity);
        Runnable back = () -> folder(server, root, entries);
        dialog.setOnCancelListener(d -> back.run());
        LinearLayout screen = screen(dialog, activity.getString(R.string.home_section_results),
                () -> { dialog.dismiss(); back.run(); });
        if (partial || matches.isEmpty()) {
            TextView status = new TextView(activity);
            status.setPadding(dp(20), dp(8), dp(20), dp(8));
            updateSearchStatus(status, true, partial
                    ? R.string.network_search_partial : R.string.home_empty_results);
            screen.addView(status);
        }
        list(screen, matches::size, (row, i) -> {
            Favourites match = matches.get(i);
            entryRow(row, dialog, server, match.path, match.entry, true);
        });
        showScreen(dialog);
    }

    private void entryRow(LinearLayout row, Dialog dialog, Server server,
                          List<String> path, RemoteFiles.Entry entry, boolean showPath) {
        String details = showPath ? android.text.TextUtils.join("/", path)
                : entry.directory || entry.size < 0 ? null
                : android.text.format.Formatter.formatFileSize(activity, entry.size);
        View link = label(row, entry.name, details,
                entry.directory ? R.drawable.ic_folder_24dp : R.drawable.ic_movie_24dp,
                () -> openEntry(dialog, server, path, entry));
        link.setOnLongClickListener(view -> {
            favouriteMenu(dialog, new Favourites(server.id, path, entry), null);
            return true;
        });
    }

    private void favouriteMenu(Dialog browser, Favourites item, Runnable refresh) {
        boolean added = item.contains(activity);
        new AlertDialog.Builder(activity).setTitle(item.entry.name)
                .setItems(new CharSequence[]{activity.getText(added
                        ? R.string.network_unfavourite : R.string.network_favourite)}, (d, which) -> {
                    item.set(activity, !added);
                    if (refresh != null) {
                        browser.dismiss();
                        refresh.run();
                    }
                }).show();
    }

    private void openEntry(Dialog dialog, Server server, List<String> path, RemoteFiles.Entry entry) {
        dialog.dismiss();
        if (entry.directory) {
            List<String> next = new ArrayList<>(path);
            next.add(entry.name);
            browse(server, next, false);
        } else {
            open(server, path, entry);
        }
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
