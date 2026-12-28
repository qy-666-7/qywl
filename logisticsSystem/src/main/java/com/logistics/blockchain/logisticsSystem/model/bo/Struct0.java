package com.logistics.blockchain.logisticsSystem.model.bo;

import java.math.BigInteger;
import org.fisco.bcos.sdk.abi.datatypes.DynamicStruct;
import org.fisco.bcos.sdk.abi.datatypes.generated.Uint256;
import org.fisco.bcos.sdk.abi.datatypes.generated.Uint8;

public class Struct0 extends DynamicStruct {
  public BigInteger status;

  public BigInteger timestamp;

  public Struct0(Uint8 status, Uint256 timestamp) {
    super(status,timestamp);
    this.status = status.getValue();
    this.timestamp = timestamp.getValue();
  }

  public Struct0(BigInteger status, BigInteger timestamp) {
    super(new org.fisco.bcos.sdk.abi.datatypes.generated.Uint8(status),new org.fisco.bcos.sdk.abi.datatypes.generated.Uint256(timestamp));
    this.status = status;
    this.timestamp = timestamp;
  }
}
