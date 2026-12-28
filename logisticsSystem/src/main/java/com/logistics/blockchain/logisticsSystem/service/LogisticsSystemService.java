package com.logistics.blockchain.logisticsSystem.service;

import com.logistics.blockchain.logisticsSystem.constants.ContractConstants;
import com.logistics.blockchain.logisticsSystem.model.bo.*;
import java.lang.Exception;
import java.lang.String;
import java.util.Arrays;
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
public class LogisticsSystemService {
  @Value("${contract.logisticsSystemAddress}")
  private String address;

  @Autowired
  private Client client;

  @Autowired
  private UserService userService; // 新增：注入UserService

  AssembleTransactionProcessor txProcessor;

  @PostConstruct
  public void init() throws Exception {
    this.txProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(this.client, this.client.getCryptoSuite().getCryptoKeyPair());
  }

  // 新增：使用指定私钥创建交易处理器（处理异常）
  private AssembleTransactionProcessor createTxProcessorWithPrivateKey(String privateKey) throws Exception {
    try {
      CryptoKeyPair keyPair = this.client.getCryptoSuite().createKeyPair(privateKey);
      return TransactionProcessorFactory.createAssembleTransactionProcessor(this.client, keyPair);
    } catch (Exception e) {
      System.err.println("创建交易处理器失败: " + e.getMessage());
      throw new Exception("Failed to create transaction processor with private key", e);
    }
  }

  // 修改：支持用户私钥的创建订单方法（处理异常）
  public TransactionResponse createOrder(LogisticsSystemCreateOrderInputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "createOrder", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥创建订单失败: " + e.getMessage());
      throw new Exception("Failed to create order with user private key", e);
    }
  }



  // 修改：支持用户私钥的分配司机方法
  public TransactionResponse assignDrivers(LogisticsSystemAssignDriversInputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "assignDrivers", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥分配司机失败: " + e.getMessage());
      throw new Exception("Failed to assign drivers with user private key", e);
    }
  }



  // 修改：支持用户私钥的确认收货方法
  public TransactionResponse confirmReceipt(LogisticsSystemConfirmReceiptInputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "confirmReceipt", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥确认收货失败: " + e.getMessage());
      throw new Exception("Failed to confirm receipt with user private key", e);
    }
  }


  // 修改：支持用户私钥的批量更新订单状态方法
  public TransactionResponse batchUpdateOrderStatus(LogisticsSystemBatchUpdateOrderStatusInputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "batchUpdateOrderStatus", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥批量更新订单状态失败: " + e.getMessage());
      throw new Exception("Failed to batch update order status with user private key", e);
    }
  }



  // 修改：支持用户私钥的设置用户合约方法
  public TransactionResponse setUserContract(LogisticsSystemSetUserContractInputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "setUserContract", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥设置用户合约失败: " + e.getMessage());
      throw new Exception("Failed to set user contract with user private key", e);
    }
  }


  // 修改：支持用户私钥的司机取货方法(阶段1)
  public TransactionResponse pickupCargo1(LogisticsSystemPickupCargo1InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "pickupCargo1", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥司机取货失败: " + e.getMessage());
      throw new Exception("Failed to pickup cargo with user private key", e);
    }
  }



  // 修改：支持用户私钥的司机取货方法(阶段2)
  public TransactionResponse pickupCargo2(LogisticsSystemPickupCargo2InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "pickupCargo2", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥司机取货失败: " + e.getMessage());
      throw new Exception("Failed to pickup cargo with user private key", e);
    }
  }



  // 修改：支持用户私钥的司机取货方法(阶段3)
  public TransactionResponse pickupCargo3(LogisticsSystemPickupCargo3InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "pickupCargo3", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥司机取货失败: " + e.getMessage());
      throw new Exception("Failed to pickup cargo with user private key", e);
    }
  }



  // 修改：支持用户私钥的司机取货方法(阶段4)
  public TransactionResponse pickupCargo4(LogisticsSystemPickupCargo4InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "pickupCargo4", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥司机取货失败: " + e.getMessage());
      throw new Exception("Failed to pickup cargo with user private key", e);
    }
  }



  // 修改：支持用户私钥的司机取货方法(阶段5)
  public TransactionResponse pickupCargo5(LogisticsSystemPickupCargo5InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "pickupCargo5", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥司机取货失败: " + e.getMessage());
      throw new Exception("Failed to pickup cargo with user private key", e);
    }
  }



  // 修改：支持用户私钥的标记送达方法(阶段1)
  public TransactionResponse markDelivered1(LogisticsSystemMarkDelivered1InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "markDelivered1", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥标记送达失败: " + e.getMessage());
      throw new Exception("Failed to mark delivered with user private key", e);
    }
  }



  // 修改：支持用户私钥的标记送达方法(阶段2)
  public TransactionResponse markDelivered2(LogisticsSystemMarkDelivered2InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "markDelivered2", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥标记送达失败: " + e.getMessage());
      throw new Exception("Failed to mark delivered with user private key", e);
    }
  }



  // 修改：支持用户私钥的标记送达方法(阶段3)
  public TransactionResponse markDelivered3(LogisticsSystemMarkDelivered3InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "markDelivered3", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥标记送达失败: " + e.getMessage());
      throw new Exception("Failed to mark delivered with user private key", e);
    }
  }



  // 修改：支持用户私钥的标记送达方法(阶段4)
  public TransactionResponse markDelivered4(LogisticsSystemMarkDelivered4InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "markDelivered4", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥标记送达失败: " + e.getMessage());
      throw new Exception("Failed to mark delivered with user private key", e);
    }
  }



  // 修改：支持用户私钥的标记送达方法(阶段5)
  public TransactionResponse markDelivered5(LogisticsSystemMarkDelivered5InputBO input, String userPrivateKey) throws Exception {
    try {
      AssembleTransactionProcessor customTxProcessor = createTxProcessorWithPrivateKey(userPrivateKey);
      return customTxProcessor.sendTransactionAndGetResponse(this.address, ContractConstants.LogisticsSystemAbi, "markDelivered5", input.toArgs());
    } catch (Exception e) {
      System.err.println("使用用户私钥标记送达失败: " + e.getMessage());
      throw new Exception("Failed to mark delivered with user private key", e);
    }
  }



  // ... 以下为原有方法，保持不变 ...

  public CallResponse getDeliveryExists(LogisticsSystemGetDeliveryExistsInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getDeliveryExists", input.toArgs());
  }

  public CallResponse company() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "company", Arrays.asList());
  }

  public CallResponse getOrderCount() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getOrderCount", Arrays.asList());
  }

  public CallResponse orderCount() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "orderCount", Arrays.asList());
  }

  public CallResponse getDeliveryWeight(LogisticsSystemGetDeliveryWeightInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getDeliveryWeight", input.toArgs());
  }

  public CallResponse getOrderStatusHistory(LogisticsSystemGetOrderStatusHistoryInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getOrderStatusHistory", input.toArgs());
  }

  public CallResponse getDriver(LogisticsSystemGetDriverInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getDriver", input.toArgs());
  }

  public CallResponse getDeliveries(LogisticsSystemDeliveriesInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "deliveries", input.toArgs());
  }

  public CallResponse getUserOrders(LogisticsSystemGetUserOrdersInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getUserOrders", input.toArgs());
  }

  public CallResponse getDeliveryTime(LogisticsSystemGetDeliveryTimeInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getDeliveryTime", input.toArgs());
  }

  public CallResponse stringInfos(LogisticsSystemStringInfosInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "stringInfos", input.toArgs());
  }

  public CallResponse userContract() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "userContract", Arrays.asList());
  }

  public CallResponse timeOracle() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "timeOracle", Arrays.asList());
  }

  public CallResponse driverInfos(LogisticsSystemDriverInfosInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "driverInfos", input.toArgs());
  }

  public CallResponse basicOrders(LogisticsSystemBasicOrdersInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "basicOrders", input.toArgs());
  }

  public CallResponse getDeliveryPhotoHash(LogisticsSystemGetDeliveryPhotoHashInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.LogisticsSystemAbi, "getDeliveryPhotoHash", input.toArgs());
  }
}
