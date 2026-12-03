package com.grainshield.warehouse;

import com.grainshield.entity.RiskAlert;
import com.grainshield.entity.SupplyNode;
import com.grainshield.enums.*;
import com.grainshield.repository.RiskAlertRepository;
import com.grainshield.service.OperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StockAlertServiceTests {
 private final BalanceRepo balances=mock(BalanceRepo.class);
 private final RiskAlertRepository alerts=mock(RiskAlertRepository.class);
 private final StockAlertService service=new StockAlertService(balances,mock(RoomRepo.class),mock(GrainRepo.class),alerts,mock(OperationLogService.class));
 private Room room;private Grain grain;private Balance balance;
 @BeforeEach void setup(){
  ReflectionTestUtils.setField(service,"enabled",true);
  SupplyNode node=new SupplyNode();node.setId(1L);node.setName("Warehouse");
  room=new Room();room.setId(2L);room.setCode("TEST");room.setName("Room");room.setWarehouse(node);
  grain=new Grain();grain.setId(3L);grain.setName("Rice");grain.setUnit("t");
  balance=new Balance();balance.setQuantity(new BigDecimal("5"));balance.setMinStock(new BigDecimal("20"));
  when(balances.findByRoomIdAndGrainId(2L,3L)).thenReturn(Optional.of(balance));
  when(alerts.findOpenByRoomAndGrain(eq(2L),eq(3L),eq(RiskType.WAREHOUSE_STOCK),anyList())).thenReturn(List.of());
 }
 @Test void lowStockCreatesLinkedCriticalAlert(){
  assertTrue(service.evaluate(room,grain));
  ArgumentCaptor<RiskAlert> c=ArgumentCaptor.forClass(RiskAlert.class);verify(alerts).save(c.capture());
  RiskAlert a=c.getValue();assertEquals(AlertStatus.NEW,a.getStatus());assertEquals(AlarmLevel.CRITICAL,a.getLevel());
  assertSame(room,a.getRoom());assertSame(grain,a.getGrain());assertSame(room.getWarehouse(),a.getNode());assertTrue(a.getSuggestion().contains("15.00"));
 }
 @Test void existingAlertIsReusedAndAdviceTracksTheNewShortage(){
  RiskAlert a=new RiskAlert();a.setCode("WSexisting");a.setDetail("old detail");a.setSuggestion("old advice");a.setLevel(AlarmLevel.CRITICAL);
  when(alerts.findOpenByRoomAndGrain(eq(2L),eq(3L),eq(RiskType.WAREHOUSE_STOCK),anyList())).thenReturn(List.of(a));
  balance.setQuantity(new BigDecimal("15"));assertTrue(service.evaluate(room,grain));
  verify(alerts).save(a);assertEquals("WSexisting",a.getCode());assertEquals(AlarmLevel.HIGH,a.getLevel());assertTrue(a.getSuggestion().contains("5.00"));
 }
 @Test void replenishmentToExactThresholdClosesAllOpenAlerts(){
  RiskAlert first=new RiskAlert(),second=new RiskAlert();first.setStatus(AlertStatus.NEW);second.setStatus(AlertStatus.ANALYZING);
  when(alerts.findOpenByRoomAndGrain(eq(2L),eq(3L),eq(RiskType.WAREHOUSE_STOCK),anyList())).thenReturn(List.of(first,second));
  balance.setQuantity(new BigDecimal("20"));assertTrue(service.evaluate(room,grain));
  for(RiskAlert a:List.of(first,second)){assertEquals(AlertStatus.CLOSED,a.getStatus());assertEquals("system",a.getHandledBy());assertNotNull(a.getHandledAt());verify(alerts).save(a);}
 }
}
