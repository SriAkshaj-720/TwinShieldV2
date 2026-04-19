package com.twinshield.repository;
import com.twinshield.entity.DigitalTwinProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface DigitalTwinProfileRepository extends JpaRepository<DigitalTwinProfile, Long> {
    Optional<DigitalTwinProfile> findByUserId(Long userId);
    boolean existsByUserId(Long userId);
}
