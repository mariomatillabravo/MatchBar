package com.matchbar.service;

import com.matchbar.dto.response.MatchResponse;
import com.matchbar.entity.Bar;
import com.matchbar.entity.Broadcast;
import com.matchbar.entity.Match;
import com.matchbar.exception.ApiException;
import com.matchbar.repository.BarRepository;
import com.matchbar.repository.BroadcastRepository;
import com.matchbar.repository.MatchRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MatchService {

    private final MatchRepository matchRepository;
    private final BroadcastRepository broadcastRepository;
    private final BarRepository barRepository;
    private final MongoTemplate mongoTemplate;

    /** Margen tras el saque inicial durante el cual un partido sigue considerándose "en juego". */
    private static final long IN_PROGRESS_GRACE_HOURS = 2;

    public List<MatchResponse> search(Instant from, Instant to, String competitionId, String teamId) {
        List<Criteria> parts = new ArrayList<>();
        // Si no se indica un límite inferior explícito, ocultamos los partidos ya
        // jugados: solo mostramos los que aún no han empezado o están en juego.
        Instant floor = from != null ? from : Instant.now().minus(IN_PROGRESS_GRACE_HOURS, ChronoUnit.HOURS);
        parts.add(Criteria.where("kickoffAt").gte(floor));
        if (to != null) parts.add(Criteria.where("kickoffAt").lte(to));
        if (competitionId != null)
            parts.add(Criteria.where("competition.$id").is(parseId(competitionId, "competitionId")));
        if (teamId != null) {
            ObjectId tid = parseId(teamId, "teamId");
            parts.add(new Criteria()
                    .orOperator(
                            Criteria.where("homeTeam.$id").is(tid),
                            Criteria.where("awayTeam.$id").is(tid)));
        }

        Query query = new Query();
        if (!parts.isEmpty()) query.addCriteria(new Criteria().andOperator(parts.toArray(new Criteria[0])));
        query.with(Sort.by("kickoffAt").ascending());

        return mongoTemplate.find(query, Match.class).stream()
                .filter(MatchService::isComplete)
                .map(MatchResponse::from)
                .collect(Collectors.toList());
    }

    public MatchResponse getById(String id) {
        Match m = matchRepository
                .findById(id)
                .filter(MatchService::isComplete)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Partido no encontrado"));
        return MatchResponse.from(m);
    }

    /**
     * Un partido sin competición o sin alguno de los equipos (rival aún por
     * decidir, o referencia a un documento borrado) no se puede mostrar. Lo
     * descartamos para que un solo partido incompleto no rompa el listado.
     */
    private static boolean isComplete(Match m) {
        return m.getCompetition() != null && m.getHomeTeam() != null && m.getAwayTeam() != null;
    }

    private static ObjectId parseId(String id, String paramName) {
        if (!ObjectId.isValid(id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Valor no válido para '" + paramName + "'");
        }
        return new ObjectId(id);
    }

    public void scheduleBroadcast(String userId, String matchId) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No tienes ficha de bar creada"));
        matchRepository
                .findById(matchId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Partido no encontrado"));
        if (broadcastRepository.existsByBarIdAndMatchId(bar.getId(), matchId)) return;
        broadcastRepository.save(
                Broadcast.builder().barId(bar.getId()).matchId(matchId).build());
    }

    public void cancelBroadcast(String userId, String matchId) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No tienes ficha de bar creada"));
        broadcastRepository.deleteByBarIdAndMatchId(bar.getId(), matchId);
    }

    public List<MatchResponse> upcomingByBar(String barId) {
        List<String> matchIds = broadcastRepository.findByBarId(barId).stream()
                .map(Broadcast::getMatchId)
                .collect(Collectors.toList());
        if (matchIds.isEmpty()) return List.of();
        Instant now = Instant.now();
        Instant until = now.plus(15, ChronoUnit.DAYS);
        return matchRepository.findAllById(matchIds).stream()
                .filter(MatchService::isComplete)
                .filter(m -> m.getKickoffAt() != null
                        && !m.getKickoffAt().isBefore(now)
                        && !m.getKickoffAt().isAfter(until))
                .sorted(java.util.Comparator.comparing(Match::getKickoffAt))
                .map(MatchResponse::from)
                .collect(Collectors.toList());
    }

    public List<MatchResponse> listScheduledByBar(String userId) {
        Bar bar = barRepository
                .findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No tienes ficha de bar creada"));
        List<String> matchIds = broadcastRepository.findByBarId(bar.getId()).stream()
                .map(Broadcast::getMatchId)
                .collect(Collectors.toList());
        if (matchIds.isEmpty()) return List.of();
        return matchRepository.findAllById(matchIds).stream()
                .filter(MatchService::isComplete)
                .map(MatchResponse::from)
                .collect(Collectors.toList());
    }
}
