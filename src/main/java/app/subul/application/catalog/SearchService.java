package app.subul.application.catalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.RankedClip;
import app.subul.domain.catalog.SearchText;
import app.subul.domain.catalog.VideoLinkParser;
import app.subul.domain.catalog.VideoRef;

/**
 * The admin's search over abwab and clips (Adel, 8 Dec 2026, NEXT-TASKS N8): hidden ones included and marked, Arabic
 * spelling differences ignored ({@link SearchText}). Admin only; users get their own search later (N11).
 *
 * <p>It reads every bab and clip and filters in memory: abwab number in the tens and clips in the hundreds, so one read
 * is cheaper than keeping a search index. Past a few thousand clips, move the matching into SQL.
 */
@Service
public class SearchService {

    /** The longest query accepted. */
    public static final int MAX_QUERY = 100;

    private final BabRepository babs;
    private final ClipRepository clips;

    public SearchService(BabRepository babs, ClipRepository clips) {
        this.babs = babs;
        this.clips = clips;
    }

    /** A bab a clip is in: enough to name it and say whether users see it. */
    public record BabRef(long id, String name, boolean published) {
    }

    /** A clip found: the clip, whether users see it, and the abwab it is in. */
    public record ClipHit(ClipView clip, boolean published, List<BabRef> babs) {
    }

    /** What the search found: at most {@code limit} of each kind, and how many there are in all. */
    public record Result(String query, List<Bab> abwab, int abwabTotal, List<ClipHit> clips, int clipsTotal) {
    }

    @Transactional(readOnly = true)
    public Result search(String query, int limit) {
        List<String> words = SearchText.words(linkToId(query));
        if (words.isEmpty()) {
            throw DomainException.invalid("q", "Type something to search for");
        }
        if (query.length() > MAX_QUERY) {
            throw DomainException.invalid("q", "At most " + MAX_QUERY + " characters");
        }
        List<Bab> allBabs = babs.findAll();
        List<Bab> foundBabs = allBabs.stream()
                .filter(b -> SearchText.matches(words, b.name(), b.description(), b.slug()))
                .toList();

        Map<Long, Bab> babById = allBabs.stream().collect(Collectors.toMap(Bab::id, Function.identity()));
        Map<Long, List<Long>> babIdsByClip = clips.babIdsByClip();
        List<RankedClip> found = new ArrayList<>();
        for (RankedClip rc : clips.all()) {
            if (matches(words, rc.clip())) {
                found.add(rc);
            }
        }
        // A match in the title first, then the others; newest first in each (all() is newest first, sort is stable).
        found.sort(Comparator.comparing((RankedClip rc) -> !SearchText.matches(words, rc.clip().title())));
        List<ClipHit> hits = found.stream().limit(limit).map(rc -> hit(rc, babIdsByClip, babById)).toList();
        return new Result(query.strip(), foundBabs.stream().limit(limit).toList(), foundBabs.size(), hits, found.size());
    }

    /** Words this short, or these, say nothing about which clip it is. Written as {@link SearchText} compares them. */
    private static final Set<String> COMMON = Set.of("من", "في", "علي", "عن", "الي", "ان", "او", "مع", "هذا", "هذه", "ذلك",
            "التي", "الذي", "ما", "لا", "يا", "و", "the", "a", "an", "of", "and", "to", "in", "on", "for", "with");

    /**
     * Clips that may be the same episode as a link titled {@code title} (doc 41): a suggestion's SoundCloud link for a
     * clip we have from YouTube shares no link with it, but its title usually shares most words with the clip's title
     * or its video's title. A clip counts when at least two words are shared and they are 60% of the shorter title's
     * words; best first, at most {@code limit}. Spelling differences are ignored as in the search; punctuation too.
     */
    @Transactional(readOnly = true)
    public List<ClipHit> similar(String title, int limit) {
        Set<String> ours = keyWords(title);
        if (ours.size() < 2) {
            return List.of();
        }
        record Scored(RankedClip clip, double score) {
        }
        List<Scored> scored = new ArrayList<>();
        for (RankedClip rc : clips.all()) {
            double best = Math.max(overlap(ours, keyWords(rc.clip().title())),
                    rc.clip().video() == null ? 0 : overlap(ours, keyWords(rc.clip().video().title())));
            if (best > 0) {
                scored.add(new Scored(rc, best));
            }
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed());
        Map<Long, Bab> babById = babs.findAll().stream().collect(Collectors.toMap(Bab::id, Function.identity()));
        Map<Long, List<Long>> babIdsByClip = clips.babIdsByClip();
        return scored.stream().limit(limit).map(s -> hit(s.clip(), babIdsByClip, babById)).toList();
    }

    /** The share of the shorter title's words found in the other; 0 under two shared words or under 60%. */
    static double overlap(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        long shared = a.stream().filter(b::contains).count();
        double share = (double) shared / Math.min(a.size(), b.size());
        return shared >= 2 && share >= 0.6 ? share : 0;
    }

    static Set<String> keyWords(String text) {
        Set<String> words = new HashSet<>();
        for (String w : SearchText.normalize(text).replaceAll("[^\\p{L}\\p{N}]+", " ").split(" ")) {
            if (!w.isBlank() && !COMMON.contains(w)) {
                words.add(w);
            }
        }
        return words;
    }

    private static ClipHit hit(RankedClip rc, Map<Long, List<Long>> babIdsByClip, Map<Long, Bab> babById) {
        return new ClipHit(rc.clip(), rc.published(), babIdsByClip.getOrDefault(rc.clip().id(), List.of()).stream()
                .map(babById::get)
                .filter(b -> b != null)
                .map(b -> new BabRef(b.id(), b.name(), b.published()))
                .toList());
    }

    /**
     * A clip matches on its title, summary, source, its link's title and channel, and its links (paste a link to find
     * its clip). A query of digits alone also finds the clip with that id.
     */
    private static boolean matches(List<String> words, ClipView c) {
        if (words.size() == 1 && words.get(0).matches("\\d{1,18}") && Long.parseLong(words.get(0)) == c.id()) {
            return true;
        }
        List<String> fields = new ArrayList<>(List.of(nz(c.title()), nz(c.summary())));
        if (c.source() != null) {
            fields.add(nz(c.source().name()));
        }
        if (c.video() != null) {
            fields.add(nz(c.video().title()));
            fields.add(nz(c.video().channelTitle()));
        }
        for (ClipView.Link link : c.links()) {
            fields.add(nz(link.url()));
        }
        return SearchText.matches(words, fields.toArray(String[]::new));
    }

    /**
     * A pasted link is searched by its video's id, so «https://youtu.be/ID?t=75» finds the clip stored as
     * «https://www.youtube.com/watch?v=ID». Anything else is searched as typed.
     */
    private static String linkToId(String query) {
        String q = query == null ? "" : query.strip();
        if (!q.contains("://") || q.contains(" ")) {
            return q;
        }
        return VideoLinkParser.parse(q)
                .filter(ref -> ref.externalId() != null && !ref.externalId().isBlank())
                .map(VideoRef::externalId)
                .orElse(q);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
