package com.brouken.player;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// A screen's other layouts (on its side, on a tablet) must have every view its main one has:
// code finds views by id, and one missing in a single variant crashed Film info on tablets
public class LayoutVariantsTest {

    private static final Pattern ID = Pattern.compile("@\\+id/([A-Za-z0-9_]+)");
    private static final Pattern INCLUDE = Pattern.compile("<include\\s[^>]*\\blayout=\"@layout/([A-Za-z0-9_]+)\"");
    private static final Pattern FILM_VIEW = Pattern.compile("findViewById\\(R\\.id\\.(film_[A-Za-z0-9_]+)\\)");

    @Test
    public void everyVariantHasTheMainLayoutsViews() throws IOException {
        final File res = new File("src/main/res");
        final File main = new File(res, "layout");
        assertTrue("run from the app module", main.isDirectory());
        final List<String> missing = new ArrayList<>();
        final File[] dirs = res.listFiles((dir, name) -> name.startsWith("layout-"));
        for (final File variant : dirs == null ? new File[0] : dirs) {
            final File[] files = variant.listFiles((dir, name) -> name.endsWith(".xml"));
            for (final File file : files == null ? new File[0] : files) {
                final File twin = new File(main, file.getName());
                if (!twin.isFile()) {
                    continue;
                }
                final Set<String> wanted = ids(twin);
                wanted.removeAll(ids(file));
                for (final String id : wanted) {
                    missing.add(variant.getName() + "/" + file.getName() + " lacks " + id);
                }
            }
        }
        assertTrue("views missing from a layout variant: " + missing, missing.isEmpty());
    }

    @Test
    public void filmInfoLayoutsContainEveryBoundView() throws IOException {
        final File res = new File("src/main/res");
        final String activity = read(new File("src/main/java/com/brouken/player/FilmInfoActivity.java"));
        final Set<String> required = new TreeSet<>();
        final Matcher bindings = FILM_VIEW.matcher(activity);
        while (bindings.find()) required.add(bindings.group(1));
        for (String variant : new String[]{"layout", "layout-land"}) {
            final File layout = new File(res, variant + "/activity_film_info.xml");
            final Set<String> missing = new TreeSet<>(required);
            missing.removeAll(ids(layout));
            assertTrue(variant + " is missing Film Info views: " + missing, missing.isEmpty());
        }
    }

    private static Set<String> ids(final File file) throws IOException {
        return ids(file, new TreeSet<>());
    }

    private static Set<String> ids(final File file, final Set<String> seen) throws IOException {
        final Set<String> ids = new TreeSet<>();
        if (!seen.add(file.getCanonicalPath())) return ids;
        final String layout = read(file);
        final Matcher matcher = ID.matcher(layout);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        final Matcher includes = INCLUDE.matcher(layout);
        while (includes.find()) {
            final String child = includes.group(1) + ".xml";
            final File qualified = new File(file.getParentFile(), child);
            final File fallback = new File(file.getParentFile().getParentFile(), "layout/" + child);
            ids.addAll(ids(qualified.isFile() ? qualified : fallback, seen));
        }
        return ids;
    }

    private static String read(final File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
}
