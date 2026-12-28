package com.logistics.blockchain.logisticsSystem.model.entity;

import javax.persistence.*;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Entity
@Table(name = "wuliu")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "address", unique = true, nullable = false)
    private String address;

    @Column(name = "name")
    private String name;

    @Column(name = "email", unique = true)
    private String email;

    @Column(name = "role")
    private Integer role;

    @Column(name = "is_active")
    private Boolean isActive;

    @Column(name = "public_key")
    private String publicKey; // 添加公钥字段

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // 新增构造函数，包含公钥
    public UserEntity(String address, String name, String email, Integer role, String publicKey) {
        this.address = address;
        this.name = name;
        this.email = email;
        this.role = role;
        this.publicKey = publicKey;
        this.isActive = true;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }


    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
