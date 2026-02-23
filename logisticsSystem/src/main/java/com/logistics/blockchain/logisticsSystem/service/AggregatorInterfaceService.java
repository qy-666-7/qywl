package com.logistics.blockchain.logisticsSystem.service;

import com.logistics.blockchain.logisticsSystem.constants.ContractConstants;
import com.logistics.blockchain.logisticsSystem.model.bo.AggregatorInterfaceGetAnswerInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.AggregatorInterfaceGetTimestampInputBO;
import java.lang.Exception;
import java.lang.String;
import java.util.Arrays;
import javax.annotation.PostConstruct;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.fisco.bcos.sdk.client.Client;
import org.fisco.bcos.sdk.transaction.manager.AssembleTransactionProcessor;
import org.fisco.bcos.sdk.transaction.manager.TransactionProcessorFactory;
import org.fisco.bcos.sdk.transaction.model.dto.CallResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@NoArgsConstructor
@Data
public class AggregatorInterfaceService {
  @Value("${contract.aggregatorInterfaceAddress}")
  private String address;

  @Autowired
  private Client client;

  AssembleTransactionProcessor txProcessor;

  @PostConstruct
  public void init() throws Exception {
    this.txProcessor = TransactionProcessorFactory.createAssembleTransactionProcessor(this.client, this.client.getCryptoSuite().getCryptoKeyPair());
  }

  public CallResponse latestTimestamp() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.AggregatorInterfaceAbi, "latestTimestamp", Arrays.asList());
  }

  public CallResponse getAnswer(AggregatorInterfaceGetAnswerInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.AggregatorInterfaceAbi, "getAnswer", input.toArgs());
  }

  public CallResponse latestAnswer() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.AggregatorInterfaceAbi, "latestAnswer", Arrays.asList());
  }

  public CallResponse latestRound() throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.AggregatorInterfaceAbi, "latestRound", Arrays.asList());
  }

  public CallResponse getTimestamp(AggregatorInterfaceGetTimestampInputBO input) throws Exception {
    return this.txProcessor.sendCall(this.client.getCryptoSuite().getCryptoKeyPair().getAddress(), this.address, ContractConstants.AggregatorInterfaceAbi, "getTimestamp", input.toArgs());
  }
}
