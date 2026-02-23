package com.logistics.blockchain.logisticsSystem.model.bo;

import java.lang.Boolean;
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
public class LogisticsSystemConfirmReceiptInputBO {
  private BigInteger orderId;

  private Boolean accept;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(orderId);
    args.add(accept);
    return args;
  }
}
