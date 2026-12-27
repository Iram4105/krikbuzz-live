package com.krikbuzz.backend;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.MatchDoc;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.MatchRepository;
import com.krikbuzz.backend.service.MatchLock;
import com.krikbuzz.backend.service.PredictionRecoveryService;
import com.krikbuzz.backend.service.PredictionService;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class PredictionRecoveryServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void recoversCompletedOverAndIgnoresCurrentIncompleteOver() {
        MatchRepository matches = mock(MatchRepository.class);
        BallRepository balls = mock(BallRepository.class);
        PredictionService predictions = mock(PredictionService.class);
        MatchLock lock = mock(MatchLock.class);

        MatchDoc match = new MatchDoc();
        match.setId("demo");
        match.setInnings(1);
        when(matches.findAll()).thenReturn(List.of(match));

        BallDoc sixthLegalBall = new BallDoc();
        sixthLegalBall.setMatchId("demo");
        sixthLegalBall.setInnings(1);
        sixthLegalBall.setOverNum(0);
        sixthLegalBall.setBallInOver(6);
        sixthLegalBall.setLegal(true);

        BallDoc currentBall = new BallDoc();
        currentBall.setMatchId("demo");
        currentBall.setInnings(1);
        currentBall.setOverNum(1);
        currentBall.setBallInOver(2);
        currentBall.setLegal(true);

        when(balls.findByMatchIdAndInningsOrderBySeqAsc("demo", 1))
            .thenReturn(List.of(sixthLegalBall, currentBall));
        doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get())
            .when(lock).withLock(eq("demo"), any(Supplier.class));

        new PredictionRecoveryService(matches, balls, predictions, lock).recoverCompletedOvers();

        verify(predictions).scoreOver("demo", 1, 0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void recoversFinalPartialOverWhenInningsEnds() {
        MatchRepository matches = mock(MatchRepository.class);
        BallRepository balls = mock(BallRepository.class);
        PredictionService predictions = mock(PredictionService.class);
        MatchLock lock = mock(MatchLock.class);

        MatchDoc match = new MatchDoc();
        match.setId("demo");
        match.setInnings(1);
        when(matches.findAll()).thenReturn(List.of(match));

        BallDoc finalWicket = new BallDoc();
        finalWicket.setMatchId("demo");
        finalWicket.setInnings(1);
        finalWicket.setOverNum(3);
        finalWicket.setBallInOver(4);
        finalWicket.setLegal(true);
        finalWicket.setTotals(120, 10, 22);

        when(balls.findByMatchIdAndInningsOrderBySeqAsc("demo", 1)).thenReturn(List.of(finalWicket));
        doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get())
            .when(lock).withLock(eq("demo"), any(Supplier.class));

        new PredictionRecoveryService(matches, balls, predictions, lock).recoverCompletedOvers();

        verify(predictions).scoreOver("demo", 1, 3);
    }
}
