package br.com.clubebolinha.programinha;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface ProgramKeyRepository extends JpaRepository<ProgramKey, Long> {
    Optional<ProgramKey> findByKeyHash(String keyHash);
}
