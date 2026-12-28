package com.logistics.blockchain.logisticsSystem.repository;

import com.logistics.blockchain.logisticsSystem.model.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    Optional<UserEntity> findByAddress(String address);

    boolean existsByAddress(String address);

    boolean existsByEmail(String email);
}
