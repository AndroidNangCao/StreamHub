package com.nhom02.streamwire.cloud;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class DemoVideoSeed {
    private static final String OLD_MEDIA_BASE =
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/";
    private static final String BUNNY_ID = "demo-big-buck-bunny";
    private static final String SINTEL_ID = "demo-sintel";
    private static final String BUNNY_URL =
            "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4";
    private static final String SINTEL_URL = "https://media.w3.org/2010/05/sintel/trailer.mp4";
    private static final String BUNNY_POSTER = "https://media.w3.org/2010/05/bunny/poster.png";
    private static final String SINTEL_POSTER = "https://media.w3.org/2010/05/sintel/poster.png";

    private DemoVideoSeed() {}

    static Task<Void> create(FirebaseFirestore cloud) {
        CollectionReference videos = cloud.collection("videos");
        DocumentReference bunny = videos.document(BUNNY_ID);
        DocumentReference sintel = videos.document(SINTEL_ID);

        // Fixed IDs and transactional reads protect against concurrent startup syncs.
        return cloud.runTransaction(transaction -> {
            if (transaction.get(bunny).exists() || transaction.get(sintel).exists()) {
                return null;
            }
            transaction.set(bunny, video(BUNNY_ID, "Big Buck Bunny", BUNNY_URL, BUNNY_POSTER, 2008, "09:56"));
            transaction.set(sintel, video(SINTEL_ID, "Sintel (Trailer)", SINTEL_URL, SINTEL_POSTER, 2010, "00:52"));
            return null;
        });
    }

    static boolean needsRepair(DocumentSnapshot video) {
        if (Boolean.TRUE.equals(video.getBoolean("_deleted"))) return false;
        String url = video.getString("video_url");
        return !Objects.equals(url, resolveMediaUrl(video.getId(), url));
    }

    /** Keeps cached demo videos playable while the old Firestore records await an admin sync. */
    public static String resolveMediaUrl(String videoId, String url) {
        if (BUNNY_ID.equals(videoId) && (OLD_MEDIA_BASE + "BigBuckBunny.mp4").equals(url)) {
            return BUNNY_URL;
        }
        if (SINTEL_ID.equals(videoId) && (OLD_MEDIA_BASE + "Sintel.mp4").equals(url)) {
            return SINTEL_URL;
        }
        return url;
    }

    public static String bundledMediaUrl(String videoId, String url) {
        if (BUNNY_ID.equals(videoId) && BUNNY_URL.equals(url)) {
            return "asset:///demo/big-buck-bunny.mp4";
        }
        if (SINTEL_ID.equals(videoId) && SINTEL_URL.equals(url)) {
            return "asset:///demo/sintel-trailer.mp4";
        }
        return null;
    }

    static Task<DocumentSnapshot> repair(FirebaseFirestore cloud, DocumentReference reference) {
        return cloud.<Void>runTransaction(transaction -> {
            DocumentSnapshot current = transaction.get(reference);
            if (!needsRepair(current)) return null;

            boolean bunny = BUNNY_ID.equals(current.getId());
            String oldPoster = OLD_MEDIA_BASE + "images/" + (bunny ? "BigBuckBunny" : "Sintel") + ".jpg";
            Map<String, Object> updates = new HashMap<>();
            updates.put("video_url", resolveMediaUrl(current.getId(), current.getString("video_url")));
            if (oldPoster.equals(current.getString("thumbnail_url"))) {
                updates.put("thumbnail_url", bunny ? BUNNY_POSTER : SINTEL_POSTER);
            }
            if (!bunny) {
                if ("Sintel".equals(current.getString("title"))) updates.put("title", "Sintel (Trailer)");
                if ("14:48".equals(current.getString("duration"))) updates.put("duration", "00:52");
            }
            updates.put("_server_updated_at", FieldValue.serverTimestamp());
            transaction.update(reference, updates);
            return null;
        }).onSuccessTask(unused -> reference.get(Source.SERVER));
    }

    private static Map<String, Object> video(String id, String title, String url, String poster,
                                             int year, String duration) {
        Map<String, Object> data = new HashMap<>();
        data.put("id", id);
        data.put("title", title);
        data.put("description", "Phim hoạt hình ngắn của Blender Foundation.");
        data.put("video_url", url);
        data.put("thumbnail_url", poster);
        data.put("views", "0");
        data.put("duration", duration);
        data.put("release_year", year);
        data.put("category", "Hoạt hình");
        data.put("status", "ACTIVE");
        data.put("_deleted", false);
        data.put("_server_updated_at", FieldValue.serverTimestamp());
        return data;
    }
}
