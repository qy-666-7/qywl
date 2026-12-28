package com.logistics.blockchain.logisticsSystem.service;

import com.logistics.blockchain.logisticsSystem.constants.ContractConstants;
import com.logistics.blockchain.logisticsSystem.model.bo.UserActivateUserInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserDeactivateUserInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserGetRoleInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserGetUserInfoInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserRegisterInputBO;
import java.lang.Exception;
import java.lang.String;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.PostConstruct;
import lombok.Data;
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
@Data
public class UserService {
  @Value("${contract.userAddress}")
  private String address;

  private final Client client;
  private AssembleTransactionProcessor txProcessor;

  // 构造函数注入
  @Autowired
  public UserService(Client client) {
    this.client = client;
  }

  @PostConstruct
  public void init() throws Exception {
    this.txProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(this.client, this.client.getCryptoSuite().getCryptoKeyPair());
  }


  public TransactionResponse activateUser(UserActivateUserInputBO input, String userPrivateKey) throws Exception {
    try {
      // 使用用户私钥创建交易处理器
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(
              this.address,
              ContractConstants.UserAbi,
              "activateUser",
              input.toArgs()
      );
    } catch (Exception e) {
      System.err.println("激活用户失败：" + e.getMessage());
      throw new Exception("Failed to activate user with user private key", e);
    }
  }

  // 添加：使用指定私钥创建交易处理器的辅助方法
  private AssembleTransactionProcessor createTxProcessorWithPrivateKey(String privateKey) throws Exception {
    CryptoKeyPair keyPair = this.client.getCryptoSuite().createKeyPair(privateKey);
    return TransactionProcessorFactory.createAssembleTransactionProcessor(this.client, keyPair);
  }


  public CallResponse getUserInfo(UserGetUserInfoInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.UserAbi, "getUserInfo", input.toArgs());
  }

  public TransactionResponse deactivateUser(UserDeactivateUserInputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(
              this.address,
              ContractConstants.UserAbi,
              "deactivateUser",
              input.toArgs()
      );
    } catch (Exception e) {
      System.err.println("停用用户失败：" + e.getMessage());
      throw new Exception("Failed to deactivate user with user private key", e);
    }
  }
// ... existing code ...


  public CallResponse getRole(UserGetRoleInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.UserAbi, "getRole", input.toArgs());
  }

  public TransactionResponse registerWithKeyPair(UserRegisterInputBO input, CryptoKeyPair keyPair) throws Exception {
    // 创建使用指定密钥对的交易处理器
    AssembleTransactionProcessor customTxProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(
            this.client,
            keyPair
    );
    return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.UserAbi, "register", input.toArgs());
  }

  /**
   * 使用指定私钥查询用户信息
   * @param input 输入参数
   * @param privateKey 用户私钥
   * @return 调用响应
   */
  public CallResponse getUserInfoWithKey(UserGetUserInfoInputBO input, String privateKey) throws Exception {
    CryptoKeyPair keyPair = this.client.getCryptoSuite().createKeyPair(privateKey);
    AssembleTransactionProcessor customTxProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(
            this.client,
            keyPair
    );
    return customTxProcessor.sendCall(
            keyPair.getAddress(),
            this.address,
            ContractConstants.UserAbi,
            "getUserInfo",
            input.toArgs()
    );
  }


  /**
   * 使用指定私钥查询用户角色
   * @param input 输入参数
   * @param privateKey 用户私钥
   * @return 调用响应
   */
  public CallResponse getRoleWithKey(UserGetRoleInputBO input, String privateKey) throws Exception {
    CryptoKeyPair keyPair = this.client.getCryptoSuite().createKeyPair(privateKey);
    AssembleTransactionProcessor customTxProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(
            this.client,
            keyPair
    );
    return customTxProcessor.sendCall(
            keyPair.getAddress(),
            this.address,
            ContractConstants.UserAbi,
            "getRole",
            input.toArgs()
    );
  }


}
