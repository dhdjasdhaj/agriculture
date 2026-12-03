package com.grainshield.warehouse;
import com.grainshield.enums.*;
import com.grainshield.repository.SupplyNodeRepository;
import com.grainshield.service.*;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static com.grainshield.warehouse.WarehouseDtos.*;

@Service @RequiredArgsConstructor @Transactional
public class WarehouseService {
 private final RoomRepo rooms; private final GrainRepo grains; private final BalanceRepo balances;
 private final BatchRepo batches; private final MovementRepo movements; private final OutboundRepo outbounds;
 private final TransferRepo transfers; private final ReadingRepo readings; private final SupplyNodeRepository nodes;
 private final CurrentUserService users; private final AccessService access; private final OperationLogService logs;
 private final StockAlertService stockAlerts;
 private static final BigDecimal ZERO=new BigDecimal("0.00");
 // Cache identity within this HTTP request only; never share one user's permissions with another.
 private com.grainshield.entity.SysUser user(){
  var attrs=org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
  if(attrs==null)return users.requireCurrentUser();
  String key=WarehouseService.class.getName()+".currentUser";
  var cached=attrs.getAttribute(key,org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
  if(cached instanceof com.grainshield.entity.SysUser u)return u;
  var u=users.requireCurrentUser();attrs.setAttribute(key,u,org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);return u;
 }

 private Map<String,Object> m(Object... v){Map<String,Object> r=new LinkedHashMap<>();for(int i=0;i<v.length;i+=2)r.put((String)v[i],v[i+1]);return r;}
 private <T>T missing(Optional<T> v){return v.orElseThrow(()->new EntityNotFoundException("记录不存在"));}
 private void admin(){if(user().getRole()!=Role.ADMIN)throw new AccessDeniedException("需要管理员权限");}
 private void keeper(){if(user().getRole()==Role.DISPATCHER)throw new AccessDeniedException("需要仓管权限");}
 private boolean visible(Room r){var u=user();return u.getRole()!=Role.NODE_MANAGER||u.getManagedNodes().stream().anyMatch(n->n.getId().equals(r.getWarehouse().getId()));}
 private Room scoped(long id){Room r=missing(rooms.findById(id));access.requireNodeAccess(user(),r.getWarehouse().getId());return r;}
 private Room lock(long id){scoped(id);return missing(rooms.locked(id));}
 private Grain grain(long id){return missing(grains.findById(id));}
 private Balance balance(Room r,Grain g){return balances.findByRoomIdAndGrainId(r.getId(),g.getId()).orElseGet(()->{var b=new Balance();b.setRoom(r);b.setGrain(g);return b;});}
 private BigDecimal total(Room r){return balances.findByRoomId(r.getId()).stream().map(Balance::getQuantity).reduce(ZERO,BigDecimal::add);}
 private void check(boolean valid,String msg){if(!valid)throw new IllegalArgumentException(msg);}
 private void date(LocalDate d){check(d!=null&&!d.isAfter(LocalDate.now()),"业务日期不能晚于今天");}
 private String doc(String prefix){return prefix+"-"+UUID.randomUUID().toString().replace("-","").substring(0,24);}
 private void log(String action,String value){logs.log("仓储ERP",action,value);}
 private Map<String,Object> roomView(Room r){return m("id",r.getId(),"code",r.getCode(),"name",r.getName(),"warehouseId",r.getWarehouse().getId(),"warehouseName",r.getWarehouse().getName(),"capacity",r.getCapacity(),"maxTemperature",r.getMaxTemperature(),"maxHumidity",r.getMaxHumidity());}
 private Map<String,Object> grainView(Grain g){return m("id",g.getId(),"code",g.getCode(),"name",g.getName(),"unit",g.getUnit(),"remark",g.getRemark());}
 private Map<String,Object> identity(Room r,Grain g){return m("roomId",r.getId(),"roomName",r.getName(),"warehouseName",r.getWarehouse().getName(),"grainId",g.getId(),"grainName",g.getName(),"unit",g.getUnit());}
 public List<Map<String,Object>> roomList(){return rooms.findAll().stream().filter(this::visible).map(this::roomView).toList();}
 public List<Map<String,Object>> grainList(){return grains.findAll().stream().map(this::grainView).toList();}
 public Map<String,Object> saveRoom(Long id,RoomInput in){
  admin();var n=missing(nodes.findById(in.warehouseId()));check(n.getType()==NodeType.WAREHOUSE,"所属节点必须是粮库");
  Room r=id==null?new Room():lock(id); if(id!=null){check(r.getCode().equals(in.code())&&r.getWarehouse().getId().equals(in.warehouseId()),"已有仓房编码及所属粮库不可更改");check(total(r).compareTo(in.capacity())<=0,"库容低于现有库存");}
  r.setCode(in.code());r.setName(in.name());r.setWarehouse(n);r.setCapacity(in.capacity());r.setMaxTemperature(in.maxTemperature());r.setMaxHumidity(in.maxHumidity());rooms.saveAndFlush(r);log("仓房维护",r.getCode());return roomView(r);
 }
 public Map<String,Object> saveGrain(Long id,GrainInput in){
  admin();check("吨".equals(in.unit()),"账套计量单位统一为吨");Grain g=id==null?new Grain():grain(id);
  if(id!=null)check(g.getCode().equals(in.code()),"已有品种编码不可更改");
  g.setCode(in.code());g.setName(in.name());g.setUnit(in.unit());g.setRemark(in.remark());grains.saveAndFlush(g);log("品种维护",g.getCode());return grainView(g);
 }
 public void deleteRoom(long id){admin();Room r=lock(id);rooms.delete(r);rooms.flush();log("删除仓房",r.getCode());}
 public void deleteGrain(long id){admin();Grain g=grain(id);grains.delete(g);grains.flush();log("删除品种",g.getCode());}
 public List<Map<String,Object>> stocks(Long rid,Long gid){
  if(rid!=null)scoped(rid);if(gid!=null)grain(gid);
  List<Map<String,Object>> result=new ArrayList<>();
  var catalogue=grains.findAll();
  Map<String,Balance> indexed=new HashMap<>();
  for(Balance b:balances.findAll())indexed.put(b.getRoom().getId()+":"+b.getGrain().getId(),b);
  for(Room r:rooms.findAll())if(visible(r)&&(rid==null||rid.equals(r.getId())))
   for(Grain g:catalogue)if(gid==null||gid.equals(g.getId())){
    Balance b=indexed.get(r.getId()+":"+g.getId());
    BigDecimal q=b==null?ZERO:b.getQuantity(),minimum=b==null?ZERO:b.getMinStock();
    var row=identity(r,g);row.putAll(m("quantity",q,"minStock",minimum,"low",StockMath.low(q,minimum)));result.add(row);
   }
  return result;
 }
 public Map<String,Object> threshold(ThresholdInput in){admin();Room r=lock(in.roomId());Grain g=grain(in.grainId());Balance b=balance(r,g);b.setMinStock(in.minStock());balances.save(b);stockAlerts.evaluate(r,g);log("预警阈值",r.getCode()+"/"+g.getCode());return stocks(r.getId(),g.getId()).get(0);}
 private Batch receiveBatch(Room r,Grain g,String no,LocalDate prod,LocalDate received,BigDecimal q){
  Batch b=batches.findByRoomIdAndGrainIdAndBatchNo(r.getId(),g.getId(),no).orElseGet(()->{var x=new Batch();x.setRoom(r);x.setGrain(g);x.setBatchNo(no);x.setProductionDate(prod);x.setReceivedOn(received);return x;});
  check(b.getProductionDate().equals(prod),"同名批次生产日期不一致");
  if(received.isBefore(b.getReceivedOn()))b.setReceivedOn(received);b.setReceivedQuantity(b.getReceivedQuantity().add(q));b.setRemaining(b.getRemaining().add(q));return batches.save(b);
 }
 private record Allocation(Batch batch,BigDecimal quantity){}
 private List<Allocation> consume(Room r,Grain g,BigDecimal q){
  List<Allocation> parts=new ArrayList<>();BigDecimal left=q;
  for(Batch b:batches.findByRoomIdAndGrainIdOrderByReceivedOnAscIdAsc(r.getId(),g.getId())){
   if(left.signum()==0)break;if(b.getRemaining().signum()<=0)continue;
   BigDecimal take=left.min(b.getRemaining());b.setRemaining(b.getRemaining().subtract(take));batches.save(b);parts.add(new Allocation(b,take));left=left.subtract(take);
  }check(left.signum()==0,"批次账与库存账不一致，请先核对");return parts;
 }
 private String trace(List<Allocation> parts){return String.join("；",parts.stream().map(p->p.batch().getBatchNo()+":"+p.quantity().setScale(2)).toList());}
 private Movement movement(Room r,Grain g,String kind,BigDecimal delta,LocalDate day,String key,String trace,String remark){
  Movement v=new Movement();v.setRoom(r);v.setGrain(g);v.setDirection(kind);v.setDelta(delta);v.setBusinessDate(day);v.setRequestKey(key);v.setDocumentNo(doc(kind));v.setOperatorName(users.username());v.setBatchDetails(trace);v.setRemark(remark);return movements.save(v);
 }
 private Map<String,Object> movementView(Movement v){var row=identity(v.getRoom(),v.getGrain());row.putAll(m("id",v.getId(),"documentNo",v.getDocumentNo(),"direction",v.getDirection(),"delta",v.getDelta(),"businessDate",v.getBusinessDate(),"operator",v.getOperatorName(),"batchDetails",v.getBatchDetails(),"remark",v.getRemark()));return row;}
 public Map<String,Object> receipt(ReceiptInput in){
  keeper();Room r=lock(in.roomId());Grain g=grain(in.grainId());BigDecimal q=StockMath.positive(in.quantity());date(in.businessDate());check(!in.productionDate().isAfter(in.businessDate()),"生产日期晚于入库日期");
  String key="IN:"+in.requestKey();var old=movements.findByRequestKey(key);
  if(old.isPresent()){var v=old.get();check(v.getRoom().getId().equals(r.getId())&&v.getGrain().getId().equals(g.getId())&&v.getDelta().compareTo(q)==0&&v.getBusinessDate().equals(in.businessDate())&&v.getBatchDetails().equals(in.batchNo()),"重复请求的业务内容发生变化");var b=missing(batches.findByRoomIdAndGrainIdAndBatchNo(r.getId(),g.getId(),in.batchNo()));check(b.getProductionDate().equals(in.productionDate()),"重复请求生产日期变化");return movementView(v);}
  Balance b=balance(r,g);b.setQuantity(StockMath.afterIn(b.getQuantity(),total(r),q,r.getCapacity()));receiveBatch(r,g,in.batchNo(),in.productionDate(),in.businessDate(),q);balances.save(b);stockAlerts.evaluate(r,g);
  Movement v=movement(r,g,"IN",q,in.businessDate(),key,in.batchNo(),in.remark());log("入库",v.getDocumentNo());return movementView(v);
 }

 private Map<String,Object> outboundView(Outbound v){var row=identity(v.getRoom(),v.getGrain());row.putAll(m("id",v.getId(),"documentNo",v.getDocumentNo(),"quantity",v.getQuantity(),"businessDate",v.getBusinessDate(),"status",v.getStatus(),"requestedBy",v.getRequestedBy(),"reviewedBy",v.getReviewedBy(),"reviewedAt",v.getReviewedAt(),"remark",v.getRemark(),"reviewNote",v.getReviewNote()));return row;}
 public Map<String,Object> requestOutbound(OutboundInput in){
  keeper();Room r=lock(in.roomId());Grain g=grain(in.grainId());BigDecimal q=StockMath.positive(in.quantity());date(in.businessDate());
  var old=outbounds.findByRequestKey(in.requestKey());if(old.isPresent()){Outbound v=old.get();check(v.getRoom().getId().equals(r.getId())&&v.getGrain().getId().equals(g.getId())&&v.getQuantity().compareTo(q)==0&&v.getBusinessDate().equals(in.businessDate()),"重复申请内容变化");return outboundView(v);}
  StockMath.afterOut(balance(r,g).getQuantity(),q);Outbound v=new Outbound();v.setRoom(r);v.setGrain(g);v.setQuantity(q);v.setBusinessDate(in.businessDate());v.setRequestKey(in.requestKey());v.setDocumentNo(doc("CK"));v.setRequestedBy(users.username());v.setRemark(in.remark());outbounds.save(v);log("出库申请",v.getDocumentNo());return outboundView(v);
 }
 public Map<String,Object> decide(long id,DecisionInput in){
  admin();Outbound v=missing(outbounds.locked(id));String target="APPROVE".equals(in.decision())?"APPROVED":"REJECTED";
  if(v.getStatus().equals(target))return outboundView(v);check(v.getStatus().equals("PENDING"),"该申请已经处理");
  Room r=lock(v.getRoom().getId());if(target.equals("APPROVED")){
   Balance b=balance(r,v.getGrain());b.setQuantity(StockMath.afterOut(b.getQuantity(),v.getQuantity()));String trace=trace(consume(r,v.getGrain(),v.getQuantity()));balances.save(b);stockAlerts.evaluate(r,v.getGrain());movement(r,v.getGrain(),"OUT",v.getQuantity().negate(),v.getBusinessDate(),"OUT:"+id,trace,v.getRemark());
  }v.setStatus(target);v.setReviewedBy(users.username());v.setReviewedAt(LocalDateTime.now());v.setReviewNote(in.note());outbounds.save(v);log("出库审批",v.getDocumentNo()+":"+target);return outboundView(v);
 }
 public List<Map<String,Object>> outboundList(){return outbounds.findAll().stream().filter(v->visible(v.getRoom())).map(this::outboundView).toList();}
 private Map<String,Object> transferView(Transfer v){return m("id",v.getId(),"documentNo",v.getDocumentNo(),"sourceRoomId",v.getSourceRoom().getId(),"sourceRoomName",v.getSourceRoom().getName(),"sourceWarehouseName",v.getSourceRoom().getWarehouse().getName(),"targetRoomId",v.getTargetRoom().getId(),"targetRoomName",v.getTargetRoom().getName(),"targetWarehouseName",v.getTargetRoom().getWarehouse().getName(),"grainId",v.getGrain().getId(),"grainName",v.getGrain().getName(),"quantity",v.getQuantity(),"businessDate",v.getBusinessDate(),"operator",v.getOperatorName(),"remark",v.getRemark());}
 public Map<String,Object> transfer(TransferInput in){
  keeper();check(!in.sourceRoomId().equals(in.targetRoomId()),"调出调入仓房不能相同");scoped(in.sourceRoomId());scoped(in.targetRoomId());
  Room first=lock(Math.min(in.sourceRoomId(),in.targetRoomId())),second=lock(Math.max(in.sourceRoomId(),in.targetRoomId()));
  Room from=first.getId().equals(in.sourceRoomId())?first:second,to=first==from?second:first;Grain g=grain(in.grainId());BigDecimal q=StockMath.positive(in.quantity());date(in.businessDate());
  var old=transfers.findByRequestKey(in.requestKey());if(old.isPresent()){var v=old.get();check(v.getSourceRoom().getId().equals(from.getId())&&v.getTargetRoom().getId().equals(to.getId())&&v.getGrain().getId().equals(g.getId())&&v.getQuantity().compareTo(q)==0&&v.getBusinessDate().equals(in.businessDate()),"重复调拨内容变化");return transferView(v);}
  Balance a=balance(from,g),b=balance(to,g);a.setQuantity(StockMath.afterOut(a.getQuantity(),q));b.setQuantity(StockMath.afterIn(b.getQuantity(),total(to),q,to.getCapacity()));
  List<Allocation> parts=consume(from,g,q);for(Allocation p:parts)receiveBatch(to,g,p.batch().getBatchNo(),p.batch().getProductionDate(),p.batch().getReceivedOn(),p.quantity());
  balances.save(a);balances.save(b);stockAlerts.evaluate(from,g);stockAlerts.evaluate(to,g);String trace=trace(parts);movement(from,g,"TRANSFER_OUT",q.negate(),in.businessDate(),"TR:"+in.requestKey()+":OUT",trace,in.remark());movement(to,g,"TRANSFER_IN",q,in.businessDate(),"TR:"+in.requestKey()+":IN",trace,in.remark());
  Transfer v=new Transfer();v.setSourceRoom(from);v.setTargetRoom(to);v.setGrain(g);v.setQuantity(q);v.setBusinessDate(in.businessDate());v.setRequestKey(in.requestKey());v.setDocumentNo(doc("DB"));v.setOperatorName(users.username());v.setRemark(in.remark());transfers.save(v);log("跨库调拨",v.getDocumentNo());return transferView(v);
 }
 public List<Map<String,Object>> transferList(){return transfers.findAll().stream().filter(v->visible(v.getSourceRoom())&&visible(v.getTargetRoom())).map(this::transferView).toList();}
 private boolean match(Room r,Grain g,Long rid,Long gid){return visible(r)&&(rid==null||rid.equals(r.getId()))&&(gid==null||gid.equals(g.getId()));}
 private void scopeFilters(Long rid,Long gid){if(rid!=null)scoped(rid);if(gid!=null)grain(gid);}
 public List<Map<String,Object>> batchList(Long rid,Long gid){
  scopeFilters(rid,gid);return batches.findAll().stream().filter(b->match(b.getRoom(),b.getGrain(),rid,gid)).map(b->{var row=identity(b.getRoom(),b.getGrain());row.putAll(m("id",b.getId(),"batchNo",b.getBatchNo(),"productionDate",b.getProductionDate(),"receivedOn",b.getReceivedOn(),"receivedQuantity",b.getReceivedQuantity(),"remaining",b.getRemaining(),"ageDays",StockMath.age(b.getProductionDate(),LocalDate.now()),"storageDays",StockMath.age(b.getReceivedOn(),LocalDate.now())));return row;}).toList();
 }
 public List<Map<String,Object>> movementList(Long rid,Long gid,LocalDate start,LocalDate end){
  scopeFilters(rid,gid);if(start!=null&&end!=null)check(!start.isAfter(end),"开始日期晚于结束日期");
  return movements.findAll().stream().filter(v->match(v.getRoom(),v.getGrain(),rid,gid)&&(start==null||!v.getBusinessDate().isBefore(start))&&(end==null||!v.getBusinessDate().isAfter(end))).map(this::movementView).toList();
 }
 private Map<String,Object> readingView(Reading v){Room r=v.getRoom();return m("id",v.getId(),"roomId",r.getId(),"roomName",r.getName(),"warehouseName",r.getWarehouse().getName(),"temperature",v.getTemperature(),"humidity",v.getHumidity(),"maxTemperature",r.getMaxTemperature(),"maxHumidity",r.getMaxHumidity(),"recordedAt",v.getRecordedAt(),"operator",v.getOperatorName(),"risks",StockMath.environment(v.getTemperature(),v.getHumidity(),r.getMaxTemperature(),r.getMaxHumidity()));}
 public Map<String,Object> reading(ReadingInput in){keeper();Room r=lock(in.roomId());Reading v=new Reading();v.setRoom(r);v.setTemperature(in.temperature());v.setHumidity(in.humidity());v.setRecordedAt(LocalDateTime.now());v.setOperatorName(users.username());readings.save(v);log("温湿度登记",r.getCode());return readingView(v);}
 public List<Map<String,Object>> latestReadings(){List<Map<String,Object>> result=new ArrayList<>();for(Room r:rooms.findAll())if(visible(r))readings.findFirstByRoomIdOrderByRecordedAtDescIdDesc(r.getId()).ifPresent(v->result.add(readingView(v)));return result;}
 public List<Map<String,Object>> alerts(){return alertsFor(stocks(null,null),latestReadings());}
 private List<Map<String,Object>> alertsFor(List<Map<String,Object>> stock,List<Map<String,Object>> latest){
  List<Map<String,Object>> result=new ArrayList<>();for(var s:stock)if(Boolean.TRUE.equals(s.get("low"))){var a=new LinkedHashMap<>(s);a.putAll(m("id","STOCK-"+s.get("roomId")+"-"+s.get("grainId"),"type","STOCK","message","库存低于最低库存"));result.add(a);}
  for(var v:latest)for(Object risk:(List<?>)v.get("risks"))result.add(m("id",risk+"-"+v.get("roomId"),"roomId",v.get("roomId"),"roomName",v.get("roomName"),"type",risk,"message",risk.equals("TEMPERATURE")?"温度超限":"湿度超限","value",v.get(risk.equals("TEMPERATURE")?"temperature":"humidity")));
  return result;
 }
 public List<Map<String,Object>> report(Long rid,Long gid,LocalDate start,LocalDate end){
  LocalDate a=start==null?LocalDate.now().withDayOfMonth(1):start,b=end==null?LocalDate.now():end;check(!a.isAfter(b),"开始日期晚于结束日期");
  var all=movements.findAll();List<Map<String,Object>> result=new ArrayList<>();
  for(var s:stocks(rid,gid)){BigDecimal opening=ZERO,in=ZERO,out=ZERO;int count=0;for(Movement v:all)if(v.getRoom().getId().equals(s.get("roomId"))&&v.getGrain().getId().equals(s.get("grainId"))){if(v.getBusinessDate().isBefore(a))opening=opening.add(v.getDelta());else if(!v.getBusinessDate().isAfter(b)){count++;if(v.getDelta().signum()>0)in=in.add(v.getDelta());else out=out.subtract(v.getDelta());}}var row=new LinkedHashMap<>(s);row.putAll(m("start",a,"end",b,"opening",opening,"inbound",in,"outbound",out,"closing",opening.add(in).subtract(out),"movementCount",count));result.add(row);}
  return result;
 }
 private String csv(Object value){String s=Objects.toString(value,"");if(s.matches("^[=+@-].*"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
 public byte[] export(Long rid,Long gid,LocalDate a,LocalDate b){
  StringBuilder text=new StringBuilder("\ufeff粮库,仓房,粮食品种,单位,开始日期,结束日期,期初库存,本期入库,本期出库,期末库存,当前库存,记录数\r\n");
  for(var r:report(rid,gid,a,b)){String[] keys={"warehouseName","roomName","grainName","unit","start","end","opening","inbound","outbound","closing","quantity","movementCount"};text.append(String.join(",",Arrays.stream(keys).map(k->csv(r.get(k))).toList())).append("\r\n");}
  return text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
 }
 public Map<String,Object> overview(){
  var room=roomList();var grain=grainList();var stock=stocks(null,null);
  var latest=latestReadings();var alarm=alertsFor(stock,latest);var outbound=outboundList();
  return m("rooms",room,"grains",grain,"stocks",stock,"batches",batchList(null,null),
   "movements",movementList(null,null,null,null),"outbounds",outbound,"transfers",transferList(),
   "readings",latest,"alerts",alarm,"summary",m("rooms",room.size(),"grains",grain.size(),
   "quantity",stock.stream().map(v->(BigDecimal)v.get("quantity")).reduce(ZERO,BigDecimal::add),
   "alerts",alarm.size(),"pending",outbound.stream().filter(v->"PENDING".equals(v.get("status"))).count()));
 }
}
