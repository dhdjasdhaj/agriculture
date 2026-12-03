package com.grainshield.warehouse;

import com.grainshield.entity.RiskAlert;
import com.grainshield.enums.AlarmLevel;
import com.grainshield.enums.AlertStatus;
import com.grainshield.enums.RiskType;
import com.grainshield.repository.RiskAlertRepository;
import com.grainshield.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * 把仓储库存跌破预警线的事实写入统一告警中心（risk_alert），
 * 供供应链“网络告警”页与监测大屏读取，并在补货达标后自动解除。
 */
@Service @RequiredArgsConstructor
public class StockAlertService {
 private static final List<AlertStatus> OPEN=List.of(AlertStatus.NEW,AlertStatus.CONFIRMED,AlertStatus.ANALYZING);
 private static final BigDecimal HALF=new BigDecimal("0.50"),QUARTER=new BigDecimal("0.25");
 private final BalanceRepo balances;private final RoomRepo rooms;private final GrainRepo grains;
 private final RiskAlertRepository alerts;private final OperationLogService logs;
 @Value("${app.warehouse.stock-alert.enabled:true}") private boolean enabled;

 /** 对单个“仓房×品种”执行判定：跌破预警线则建告警，达标则解除。 */
 @Transactional
 public boolean evaluate(Room room,Grain grain){
  if(!enabled)return false;
  var balance=balances.findByRoomIdAndGrainId(room.getId(),grain.getId()).orElse(null);
  BigDecimal quantity=balance==null?BigDecimal.ZERO:balance.getQuantity();
  BigDecimal minimum=balance==null?BigDecimal.ZERO:balance.getMinStock();
  List<RiskAlert> open=alerts.findOpenByRoomAndGrain(room.getId(),grain.getId(),RiskType.WAREHOUSE_STOCK,OPEN);
  if(minimum.signum()>0&&quantity.compareTo(minimum)<0){
   String detail=detail(room,grain,quantity,minimum),suggestion=suggestion(minimum,quantity);
   AlarmLevel level=level(quantity,minimum);
   if(open.isEmpty()){
    RiskAlert a=new RiskAlert();
    a.setCode("WS"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))+UUID.randomUUID().toString().substring(0,4).toUpperCase());
    a.setNode(room.getWarehouse());a.setRoom(room);a.setGrain(grain);a.setRiskType(RiskType.WAREHOUSE_STOCK);
    a.setLevel(level);a.setDetail(detail);a.setSuggestion(suggestion);a.setStatus(AlertStatus.NEW);a.setAlarmTime(LocalDateTime.now());
    alerts.save(a);logs.log("仓储预警","库存告警",room.getCode()+"/"+grain.getName()+" "+detail);
   }else{
    RiskAlert a=open.getFirst();
    if(!a.getDetail().equals(detail)||a.getLevel()!=level||!suggestion.equals(a.getSuggestion())){a.setDetail(detail);a.setLevel(level);a.setSuggestion(suggestion);alerts.save(a);}
   }
   return true;
  }
  if(open.isEmpty())return false;
  LocalDateTime now=LocalDateTime.now();
  for(RiskAlert a:open){a.setStatus(AlertStatus.CLOSED);a.setHandledBy("system");a.setHandledAt(now);alerts.save(a);}
  logs.log("仓储预警","库存告警解除",room.getCode()+"/"+grain.getName()+" 已达到预警线 "+minimum.setScale(2,RoundingMode.HALF_UP));
  return true;
 }

 /**
  * 全量对账：覆盖期初即低于预警线、绕过业务入口改库等情况。
  * 定时任务与启动补偿共用，返回发生变化的组合数。
  */
 @Transactional
 public int syncAll(){
  if(!enabled)return 0;
  int changed=0;
  for(Room room:rooms.findAll())for(Grain grain:grains.findAll())if(evaluate(room,grain))changed++;
  return changed;
 }

 @Scheduled(fixedDelayString="${app.warehouse.stock-alert.interval:120000}",initialDelayString="${app.warehouse.stock-alert.initial-delay:30000}")
 @Transactional
 public void scheduledSync(){syncAll();}

 private String detail(Room room,Grain grain,BigDecimal quantity,BigDecimal minimum){
  return room.getName()+"（"+room.getWarehouse().getName()+"）"+grain.getName()+"库存 "+quantity.setScale(2,RoundingMode.HALF_UP)
   +" "+grain.getUnit()+"，低于预警线 "+minimum.setScale(2,RoundingMode.HALF_UP)+" "+grain.getUnit()
   +"，缺口 "+minimum.subtract(quantity).setScale(2,RoundingMode.HALF_UP)+" "+grain.getUnit();
 }
 private String suggestion(BigDecimal minimum,BigDecimal quantity){
  return "请补货至 "+minimum.setScale(2,RoundingMode.HALF_UP)+" 以上（缺口 "+minimum.subtract(quantity).setScale(2,RoundingMode.HALF_UP)
   +"）；入库后库存达到预警线时，该告警自动解除。";
 }
 private AlarmLevel level(BigDecimal quantity,BigDecimal minimum){
  BigDecimal shortage=minimum.subtract(quantity);
  int r=shortage.divide(minimum,4,RoundingMode.HALF_UP).compareTo(HALF);
  if(r>=0)return AlarmLevel.CRITICAL;
  return shortage.divide(minimum,4,RoundingMode.HALF_UP).compareTo(QUARTER)>=0?AlarmLevel.HIGH:AlarmLevel.MEDIUM;
 }
}
