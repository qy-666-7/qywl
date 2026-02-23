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
public class LogisticsSystemGetDeliveryPhotoHashInputBO {
  private BigInteger oid;

  private BigInteger seg;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(oid);
    args.add(seg);
    return args;
  }
}
