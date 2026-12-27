package com.krikbuzz.backend.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "matches")
public class MatchDoc {
    @Id private String id;
    private String title;
    private String battingTeam;
    private String bowlingTeam;
    private int innings;
    private int currentOver;
    private int legalBalls;
    private int runs;
    private int wickets;
    private long lastSeq;
    private String status;

    private int strikerNo = 1;
    private int nonStrikerNo = 2;

    public int getStrikerNo() { return strikerNo; }
    public void setStrikerNo(int n) { strikerNo = n; }
    public int getNonStrikerNo() { return nonStrikerNo; }
    public void setNonStrikerNo(int n) { nonStrikerNo = n; }
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBattingTeam() { return battingTeam; }
    public void setBattingTeam(String battingTeam) { this.battingTeam = battingTeam; }
    public String getBowlingTeam() { return bowlingTeam; }
    public void setBowlingTeam(String bowlingTeam) { this.bowlingTeam = bowlingTeam; }
    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }
    public int getCurrentOver() { return currentOver; }
    public void setCurrentOver(int currentOver) { this.currentOver = currentOver; }
    public int getLegalBalls() { return legalBalls; }
    public void setLegalBalls(int legalBalls) { this.legalBalls = legalBalls; }
    public int getRuns() { return runs; }
    public void setRuns(int runs) { this.runs = runs; }
    public int getWickets() { return wickets; }
    public void setWickets(int wickets) { this.wickets = wickets; }
    public long getLastSeq() { return lastSeq; }
    public void setLastSeq(long lastSeq) { this.lastSeq = lastSeq; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
