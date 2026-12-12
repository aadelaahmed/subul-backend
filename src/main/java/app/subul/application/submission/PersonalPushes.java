package app.subul.application.submission;

/**
 * Port: the personal notifications a suggestion's life brings (NEXT-TASKS N19). Sent after the change is saved, on a
 * thread of its own, so a slow or failing Firebase never holds up or undoes the request. Implemented by
 * {@code infrastructure.scheduling.PersonalPushJob}.
 */
public interface PersonalPushes {

    /** «قُبل اقتراحك» to the person who suggested it. */
    void suggestionAccepted(long submissionId);

    /** «اقتراح جديد ينتظر المراجعة» to every admin. */
    void suggestionSent(long submissionId);
}
