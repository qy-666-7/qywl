package com.logistics.blockchain.logisticsSystem.model.bo;

import java.lang.Object;
import java.lang.String;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogisticsSystemCreateOrderInputBO {
  private String _receiver;

  private String _from;

  private String _to;

  private String _sName;

  private String _sPhone;

  private String _rName;

  private String _rPhone;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(_receiver);
    args.add(_from);
    args.add(_to);
    args.add(_sName);
    args.add(_sPhone);
    args.add(_rName);
    args.add(_rPhone);
    return args;
  }
}
