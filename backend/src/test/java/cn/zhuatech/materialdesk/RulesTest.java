package cn.zhuatech.materialdesk;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class RulesTest {
  @Test
  void cents() {
    assertEquals(201, Rules.money("2.01"));
  }

  @Test
  void precision() {
    assertThrows(Problem.class, () -> Rules.money("1.003"));
  }

  @Test
  void date() {
    assertThrows(Problem.class, () -> Book.date("2026-02-29"));
  }

  @Test
  void negative() {
    assertThrows(Problem.class, () -> Book.qty(Map.of("qty", "-1")));
  }

  @Test
  void zero() {
    assertThrows(Problem.class, () -> Book.qty(Map.of("qty", "0")));
  }

  @Test
  void password() {
    assertThrows(Problem.class, () -> Rules.password("短密码"));
  }

  @Test
  void ratio() {
    for (int i = 1; i < 500; i++)
      for (int j = 0; j < 90; j++) {
        assertEquals(j, Book.scaled(i, j, i));
        assertTrue(Book.scaled(i / 2, j, i) <= j);
      }
  }

  @Test
  void access() {
    var user = new User(3, "staff", "员工", "员工", 1, "行政部", "申请");
    assertFalse(user.can("审批"));
    assertTrue(user.can("申请"));
    assertThrows(Problem.class, () -> user.need("打印"));
  }
}
