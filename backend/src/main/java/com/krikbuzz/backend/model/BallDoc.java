package com.krikbuzz.backend.model;

import org.springframework.data.annotation.Id;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "balls")
public class BallDoc {
    @Id private String id;
    private String matchId;
    private long seq;
    private int innings;
    private int overNum;
    private int ballInOver;
    private boolean legal;
    private int runs;
    private int extras;
    private boolean wicket;
    private String striker;
    private String bowler;
    private String eventLabel;
    private String commentary;

    private int totalRuns;
    private int totalWickets;
    private int totalLegal;
    @JsonIgnore private Instant expireAt; // set for demo balls only (TTL index)

    public int getTotalRuns() { return totalRuns; }
    public int getTotalWickets() { return totalWickets; }
    public int getTotalLegal() { return totalLegal; }
    public void setTotals(int runs, int wickets, int legal) { totalRuns = runs; totalWickets = wickets; totalLegal = legal; }
    public void setExpireAt(Instant expireAt) { this.expireAt = expireAt; }
    public String getId() { return id; }
    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }
    public long getSeq() { return seq; }
    public void setSeq(long seq) { this.seq = seq; }
    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }
    public int getOverNum() { return overNum; }
    public void setOverNum(int overNum) { this.overNum = overNum; }
    public int getBallInOver() { return ballInOver; }
    public void setBallInOver(int ballInOver) { this.ballInOver = ballInOver; }
    public boolean isLegal() { return legal; }
    public void setLegal(boolean legal) { this.legal = legal; }
    public int getRuns() { return runs; }
    public void setRuns(int runs) { this.runs = runs; }
    public int getExtras() { return extras; }
    public void setExtras(int extras) { this.extras = extras; }
    public boolean isWicket() { return wicket; }
    public void setWicket(boolean wicket) { this.wicket = wicket; }
    public String getStriker() { return striker; }
    public void setStriker(String striker) { this.striker = striker; }
    public String getBowler() { return bowler; }
    public void setBowler(String bowler) { this.bowler = bowler; }
    public String getEventLabel() { return eventLabel; }
    public void setEventLabel(String eventLabel) { this.eventLabel = eventLabel; }
    public String getCommentary() { return commentary; }
    public void setCommentary(String commentary) { this.commentary = commentary; }
}
