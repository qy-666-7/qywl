package com.logistics.blockchain.logisticsSystem.model.bo;

import java.lang.Object;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogisticsSystemPickupCargo3InputBO {
  private BigInteger orderId;

  private byte[] photoHash;

  private BigInteger weight;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(orderId);
    args.add(photoHash);
    args.add(weight);
    return args;
  }
}
