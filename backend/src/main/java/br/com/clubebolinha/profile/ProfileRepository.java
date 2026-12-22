package br.com.clubebolinha.profile;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileRepository extends JpaRepository<Profile, Long> {
    boolean existsByPuuidAndUserIdNot(String puuid, Long userId);
    List<Profile> findAllByPuuidIsNotNull();
    boolean existsByDiscordIdAndUserIdNot(String discordId, Long userId);
    List<Profile> findAllByDiscordIdIsNotNull();
}
