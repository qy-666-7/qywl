package com.logistics.blockchain.logisticsSystem.controller;

import lombok.Data;

@Data
public class LoginRequest {
    private String userAddress;
    private String privateKey;
    private String signature;
    private String challenge;
}
