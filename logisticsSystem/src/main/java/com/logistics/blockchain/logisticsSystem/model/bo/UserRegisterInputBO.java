package com.logistics.blockchain.logisticsSystem.model.bo;

import java.lang.Object;
import java.lang.String;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserRegisterInputBO {
  private String _name;

  private String _email;

  private BigInteger _role;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(_name);
    args.add(_email);
    args.add(_role);
    return args;
  }
}
