package tw.zhuyin.keyboard;

import java.util.List;

final class Candidate {
    static final int TYPE_WORD = 0;     // consumes syllables from the composer
    static final int TYPE_ASSOC = 1;    // next-word prediction after a commit
    static final int TYPE_PUNCT = 2;    // quick punctuation when idle

    final String text;
    final int consume;
    final int type;
    final List<String> words; // words to learn when picked (may be null)
    /** Original (Traditional) text; {@link #text} may be converted to Simplified for display. */
    final String source;
    /** Reading of a dictionary candidate, "ㄒㄧ ㄍㄨㄢ|13" (null if unknown). */
    final String reading;

    Candidate(String text, int consume, int type, List<String> words) {
        this(text, consume, type, words, text, null);
    }

    Candidate(String text, int consume, int type, List<String> words, String source) {
        this(text, consume, type, words, source, null);
    }

    Candidate(String text, int consume, int type, List<String> words, String source, String reading) {
        this.text = text;
        this.consume = consume;
        this.type = type;
        this.words = words;
        this.source = source;
        this.reading = reading;
    }
}
