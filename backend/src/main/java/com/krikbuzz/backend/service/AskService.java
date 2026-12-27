package com.krikbuzz.backend.service;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.MatchDoc;
import com.krikbuzz.backend.repo.BallRepository;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Answers are computed from stored balls and written from templates. No model produces a number.
 * A question containing any unrecognised word is refused, so we never answer a different question.
 */
@Service
public class AskService {
    private static final String REFUSAL = "I can't answer that from this match's data. Try the score, run rate, "
        + "overs, wickets, fours, sixes, dot balls, wides, last over, or a batter or bowler by number.";
    private static final Set<String> KNOWN = Set.of(("what what's whats is are was were the a an of in on this that current "
        + "currently innings match so far now how many much have has had been did does do hit hits score scored scoring "
        + "runs run rate overs over wickets wicket fallen lost taken take took fours four sixes six dots dot balls ball "
        + "wides wide extras last previous bowled faced by india australia xi team batting total s number tell me please "
        + "who got out").split(" "));
    private static final Pattern PLAYER = Pattern.compile("\\b(batter|bowler) (\\d{1,2})\\b");
    private static final Pattern OVER_N = Pattern.compile("\\bover (\\d{1,2})\\b");
    private final BallRepository balls;

    public AskService(BallRepository balls) { this.balls = balls; }

    public String answer(MatchDoc m, String question) {
        String q = question.toLowerCase().replaceAll("[^a-z0-9' ]", " ").replaceAll("\\s+", " ").trim();
        String batter = null;
        String bowler = null;
        Matcher p = PLAYER.matcher(q);
        while (p.find()) {
            if (p.group(1).equals("batter")) {
                if (batter != null) return REFUSAL;
                batter = "Batter " + Integer.parseInt(p.group(2));
            } else {
                if (bowler != null) return REFUSAL;
                bowler = "Bowler " + Integer.parseInt(p.group(2));
            }
        }
        q = PLAYER.matcher(q).replaceAll("");
        Integer overAsked = null;
        Matcher o = OVER_N.matcher(q);
        if (o.find()) {
            overAsked = Integer.parseInt(o.group(1));
            q = o.replaceFirst("over");
        }
        for (String word : q.trim().split(" ")) {
            if (!word.isEmpty() && !KNOWN.contains(word)) return REFUSAL;
        }
        // a team name is only answerable if that team is the one batting
        if (q.contains("india") && !m.getBattingTeam().startsWith("India")) return REFUSAL;
        if (q.contains("australia") && !m.getBattingTeam().startsWith("Australia")) return REFUSAL;

        List<BallDoc> all = balls.findByMatchIdAndInningsOrderBySeqAsc(m.getId(), m.getInnings());
        long legal = all.stream().filter(BallDoc::isLegal).count();
        if (all.isEmpty()) return "No balls have been stored for this innings yet.";
        // older balls can expire; totals are only trustworthy if the innings is complete
        if (legal != m.getLegalBalls()) return "I don't have every ball of this innings stored, so I can't answer.";
        String where = " in innings " + m.getInnings() + ".";

        if (overAsked != null || q.contains("last over") || q.contains("previous over")) {
            if (batter != null || bowler != null || !q.matches(".*\\b(runs?|score|scored)\\b.*")) return REFUSAL;
            int over = overAsked != null ? overAsked - 1 : m.getLegalBalls() / 6 - 1;
            if (over < 0 || over >= m.getLegalBalls() / 6) return "That over isn't complete yet" + where;
            int runs = all.stream().filter(b -> b.getOverNum() == over).mapToInt(b -> b.getRuns() + b.getExtras()).sum();
            return "Over " + (over + 1) + " went for " + runs + " runs" + where;
        }

        String who = batter != null ? batter : bowler;
        if (batter != null && bowler != null) return REFUSAL;
        Predicate<BallDoc> mine = batter != null ? byStriker(batter) : bowler != null ? byBowler(bowler) : b -> true;
        List<BallDoc> set = all.stream().filter(mine).toList();
        if (set.isEmpty()) return "I have no balls for " + who + where;
        String subject = who != null ? who : m.getBattingTeam();

        if (q.matches(".*\\bfours?\\b.*")) return count(set, subject, "fours", b -> b.getRuns() == 4) + where;
        if (q.matches(".*\\bsix(es)?\\b.*")) return count(set, subject, "sixes", b -> b.getRuns() == 6) + where;
        if (q.matches(".*\\bdots?\\b.*")) return count(set, subject, "dot balls", b -> b.getEventLabel().equals("DOT")) + where;
        if (q.matches(".*\\b(wides?|extras)\\b.*")) return count(set, subject, "wides", b -> !b.isLegal()) + where;
        if (q.startsWith("who")) return REFUSAL;
        if (q.contains("run rate")) {
            if (who != null || m.getLegalBalls() == 0) return REFUSAL;
            return "The run rate is " + String.format("%.2f", m.getRuns() * 6.0 / m.getLegalBalls()) + where;
        }
        if (q.matches(".*\\bwickets?\\b.*")) {
            if (batter != null) return REFUSAL;
            return count(set, bowler != null ? bowler : m.getBowlingTeam(), "wickets", BallDoc::isWicket) + where;
        }
        if (q.matches(".*\\b(score|runs?|scored|total)\\b.*")) {
            if (batter != null) return batter + " has " + set.stream().mapToInt(BallDoc::getRuns).sum() + " runs" + where;
            if (bowler != null) {
                return bowler + " has conceded " + set.stream().mapToInt(b -> b.getRuns() + b.getExtras()).sum() + " runs" + where;
            }
            return m.getBattingTeam() + " are " + m.getRuns() + "/" + m.getWickets() + " after "
                + m.getLegalBalls() / 6 + "." + m.getLegalBalls() % 6 + " overs" + where;
        }
        if (q.matches(".*\\bovers\\b.*") && who == null) {
            return m.getLegalBalls() / 6 + "." + m.getLegalBalls() % 6 + " overs have been bowled" + where;
        }
        return REFUSAL;
    }

    private static Predicate<BallDoc> byStriker(String name) { return b -> b.getStriker().equals(name); }

    private static Predicate<BallDoc> byBowler(String name) { return b -> b.getBowler().equals(name); }

    private static String count(List<BallDoc> set, String subject, String what, Predicate<BallDoc> test) {
        return subject + ": " + set.stream().filter(test).count() + " " + what;
    }
}
