package br.com.clubebolinha.series;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface SeriesRepository extends JpaRepository<Series, Long> {
}

interface SeriesPlayerRepository extends JpaRepository<SeriesPlayer, Long> {
    List<SeriesPlayer> findAllBySeriesId(Long seriesId);
    List<SeriesPlayer> findAllBySeriesIdInOrderByIdAsc(java.util.Collection<Long> seriesIds);
    void deleteAllBySeriesId(Long seriesId);
}

interface SeriesGameRepository extends JpaRepository<SeriesGame, Long> {
    List<SeriesGame> findAllBySeriesIdOrderByNumberAsc(Long seriesId);
    Optional<SeriesGame> findBySeriesIdAndNumber(Long seriesId, int number);
    long countBySeriesId(Long seriesId);
    Optional<SeriesGame> findBySubmissionId(String submissionId);
}

interface SeriesGamePlayerRepository extends JpaRepository<SeriesGamePlayer, Long> {
    List<SeriesGamePlayer> findAllByGameIdIn(java.util.Collection<Long> gameIds);
    void deleteAllByGameId(Long gameId);
}
