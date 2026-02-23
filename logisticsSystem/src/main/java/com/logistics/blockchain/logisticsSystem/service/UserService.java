package com.logistics.blockchain.logisticsSystem.service;

import com.logistics.blockchain.logisticsSystem.constants.ContractConstants;
import com.logistics.blockchain.logisticsSystem.model.bo.UserActivateUserInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserDeactivateUserInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserGetRoleInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserGetUserInfoInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserRegisterInputBO;
import java.lang.Exception;
import java.lang.String;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.PostConstruct;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.fisco.bcos.sdk.client.Client;
import org.fisco.bcos.sdk.crypto.keypair.CryptoKeyPair;
import org.fisco.bcos.sdk.transaction.manager.AssembleTransactionProcessor;
import org.fisco.bcos.sdk.transaction.manager.TransactionProcessorFactory;
import org.fisco.bcos.sdk.transaction.model.dto.CallResponse;
import org.fisco.bcos.sdk.transaction.model.dto.TransactionResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@NoArgsConstructor
@Data
public class UserService {
  @Value("${contract.userAddress}")
  private String address;

  @Autowired
  private Client client;

  AssembleTransactionProcessor txProcessor;


  @PostConstruct
  public void init() throws Exception {
    this.txProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(this.client, this.client.getCryptoSuite().getCryptoKeyPair());
  }
  // 确保这个Map是线程安全的
  private final Map<String, String> userSessionKeys = new ConcurrentHashMap<>();

  // 添加日志以便调试
  public void storeUserKey(String sessionId, String userPrivateKey) {
    userSessionKeys.put(sessionId, userPrivateKey);
    System.out.println("存储用户私钥 - SessionId: " + sessionId + ", 私钥长度: " + (userPrivateKey != null ? userPrivateKey.length() : 0));
  }

  public String getCurrentUserKey(String sessionId) {
    String key = userSessionKeys.get(sessionId);
    System.out.println("获取用户私钥 - SessionId: " + sessionId + ", 是否找到: " + (key != null));
    if (key != null) {
      System.out.println("私钥长度: " + key.length());
    }
    return key;
  }

  public void removeUserKey(String sessionId) {
    userSessionKeys.remove(sessionId);
    System.out.println("移除用户私钥 - SessionId: " + sessionId);
  }


  // 新增：创建指定密钥对的交易处理器
  public AssembleTransactionProcessor createCustomTxProcessor(String privateKey) throws Exception {
    CryptoKeyPair keyPair = this.client.getCryptoSuite().createKeyPair(privateKey);
    return TransactionProcessorFactory.createAssembleTransactionProcessor(this.client, keyPair);
  }


  public TransactionResponse activateUser(UserActivateUserInputBO input) throws Exception {
    return this.txProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.UserAbi, "activateUser", input.toArgs());
  }

  public CallResponse getUserInfo(UserGetUserInfoInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.UserAbi, "getUserInfo", input.toArgs());
  }

  public CallResponse login() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.UserAbi, "login", Arrays.asList());
  }

  public TransactionResponse deactivateUser(UserDeactivateUserInputBO input) throws Exception {
    return this.txProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.UserAbi, "deactivateUser", input.toArgs());
  }

  public CallResponse getRole(UserGetRoleInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.UserAbi, "getRole", input.toArgs());
  }

  public TransactionResponse register(UserRegisterInputBO input) throws Exception {
    return this.txProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.UserAbi, "register", input.toArgs());
  }

  public TransactionResponse registerWithKeyPair(UserRegisterInputBO input, CryptoKeyPair keyPair) throws Exception {
    // 创建使用指定密钥对的交易处理器
    AssembleTransactionProcessor customTxProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(
            this.client,
            keyPair
    );
    return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.UserAbi, "register", input.toArgs());
  }
}
