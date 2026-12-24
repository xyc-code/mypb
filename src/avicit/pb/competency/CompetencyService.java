package avicit.pb.competency;

import avicit.platform6.api.session.SessionHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import javax.servlet.http.HttpServletRequest;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;
import static avicit.pb.competency.CompetencyRules.*;

@Service
public class CompetencyService {
    private static final Logger LOG=LoggerFactory.getLogger(CompetencyService.class);
    @Autowired private JdbcTemplate jdbc;
    @Autowired private CompetencyPermission permission;
    @Autowired private PlatformTransactionManager transactionManager;
    private String user(HttpServletRequest r){String u=SessionHelper.getLoginSysUserId(r);require(!text(u).isEmpty(),"请先登录");return u;}
    private TransactionTemplate tx(){return new TransactionTemplate(transactionManager);}
    @SuppressWarnings("unchecked")
    private BigDecimal[][] readWeights(String data){
        try{return weights(new ObjectMapper().readValue(data,List.class));}
        catch(IllegalArgumentException ex){throw ex;}catch(Exception ex){throw new IllegalArgumentException("权重配置格式无效");}
    }
    public Model rule(String id){
        if(VERSION.equals(id))return legacy();
        List<Map<String,Object>> found=jdbc.queryForList("select ID,RULE_NAME,WEIGHTS,VERSION from DYN_SJ_COMP_RULE where ID=?",id);
        require(found.size()==1,"批次权重快照不存在");return ruleModel(found.get(0));
    }
    private Model ruleModel(Map<String,Object> row){return new Model(text(row.get("ID")),text(row.get("RULE_NAME")),((Number)row.get("VERSION")).longValue(),readWeights(text(row.get("WEIGHTS"))));}
    public Model currentRule(HttpServletRequest r){
        user(r);List<Map<String,Object>> rows=jdbc.queryForList("select ID,RULE_NAME,WEIGHTS,VERSION from DYN_SJ_COMP_RULE where VERSION=(select max(VERSION) from DYN_SJ_COMP_RULE)");
        require(rows.size()==1,"请先执行书记胜任力安装器初始化权重配置");return ruleModel(rows.get(0));
    }
    public Model saveRule(Map<String,String> data,HttpServletRequest r){
        user(r);final String name=text(data.get("name")).isEmpty()?"八维权重配置":text(data.get("name"));require(name.length()<=200,"配置名称最多200字");
        final BigDecimal[][] values=readWeights(text(data.get("weights")));
        final String encoded;try{encoded=new ObjectMapper().writeValueAsString(values);}catch(Exception ex){throw new IllegalArgumentException("权重配置格式无效");}
        try{return tx().execute(status->{
            Model current=currentRule(r);require(text(current.version).equals(text(data.get("version"))),"权重配置已被其他人修改，请重新打开配置页");
            String id="EIGHT_"+UUID.randomUUID().toString().replace("-","").substring(0,24);
            jdbc.update("insert into DYN_SJ_COMP_RULE (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,RULE_NAME,WEIGHTS) values (?,?,sysdate,?,sysdate,?,?,?,?,?,?)",id,user(r),user(r),SessionHelper.getClientIp(r),current.version+1,SessionHelper.getCurrentOrgIdentity(r),SessionHelper.getCurrentDeptId(r),name,encoded);
            return new Model(id,name,current.version+1,values);
        });}catch(DuplicateKeyException ex){throw new IllegalArgumentException("权重配置已被其他人修改，请重新打开配置页");}
    }
    public List<Map<String,Object>> batches(HttpServletRequest request){user(request);return jdbc.queryForList("select ID,BATCH_NAME,EVAL_YEAR,to_char(EVAL_DATE,'YYYY-MM-DD') EVAL_DATE,VERSION,RULE_VERSION from DYN_SJ_COMP_BATCH order by EVAL_DATE desc,CREATION_DATE desc,ID");}
    public Map<String,Object> batch(String id,HttpServletRequest request){user(request);List<Map<String,Object>> rows=jdbc.queryForList("select ID,BATCH_NAME,EVAL_YEAR,to_char(EVAL_DATE,'YYYY-MM-DD') EVAL_DATE,VERSION,RULE_VERSION from DYN_SJ_COMP_BATCH where ID=?",id);require(rows.size()==1,"测评批次不存在");return rows.get(0);}
    public Map<String,Object> saveBatch(final Map<String,String> data,final HttpServletRequest request){
        user(request);final String name=text(data.get("name")),id=text(data.get("id"));
        require(!name.isEmpty()&&name.length()<=200,"请填写200字以内的批次名称");
        final int year;try{year=Integer.parseInt(text(data.get("year")));}catch(Exception ex){throw new IllegalArgumentException("年份应为四位数字");}require(year>=1000&&year<=9999,"年份应为四位数字");
        final java.sql.Date date;try{SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd");f.setLenient(false);String raw=text(data.get("date"));java.util.Date parsed=f.parse(raw);require(raw.equals(f.format(parsed)),"测评日期格式应为yyyy-MM-dd");date=new java.sql.Date(parsed.getTime());}catch(Exception ex){throw new IllegalArgumentException("请填写有效测评日期，格式yyyy-MM-dd");}
        return tx().execute(status->{
            String saved=id;
            if(id.isEmpty()){
                saved=UUID.randomUUID().toString();
                jdbc.update("insert into DYN_SJ_COMP_BATCH (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,BATCH_NAME,EVAL_YEAR,EVAL_DATE,RULE_VERSION) values (?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?)",saved,user(request),user(request),SessionHelper.getClientIp(request),SessionHelper.getCurrentOrgIdentity(request),SessionHelper.getCurrentDeptId(request),name,year,date,currentRule(request).id);
                refreshInternal(saved,request);
            }else{
                int n=jdbc.update("update DYN_SJ_COMP_BATCH set BATCH_NAME=?,EVAL_YEAR=?,EVAL_DATE=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1 where ID=? and VERSION=?",name,year,date,user(request),SessionHelper.getClientIp(request),id,version(data.get("version")));
                require(n==1,"批次已被其他人修改，请刷新后重试");
            }
            return batch(saved,request);
        });
    }
    public int deleteBatch(String batchId,String batchVersion,HttpServletRequest r){
        user(r);
        return tx().execute(status->{
            // Lock the same batch row as roster refresh before removing its dependent scores.
            List<String> locked=jdbc.queryForList("select ID from DYN_SJ_COMP_BATCH where ID=? and VERSION=? for update",String.class,batchId,version(batchVersion));
            require(locked.size()==1,"批次已变更或已删除，请刷新后重试");
            jdbc.update("delete from DYN_SJ_COMP_SCORE where BATCH_ID=? and PARTY_ID in ("+permission.parties(r)+")",batchId);
            require(jdbc.queryForObject("select count(*) from DYN_SJ_COMP_SCORE where BATCH_ID=?",Integer.class,batchId)==0,
                    "批次包含当前数据范围外的测评记录，未删除任何数据");
            int deleted=jdbc.update("delete from DYN_SJ_COMP_BATCH where ID=?",batchId);
            require(deleted==1,"批次已变更，请刷新后重试");
            return deleted;
        });
    }
    public int refresh(String batchId,HttpServletRequest request){batch(batchId,request);return tx().execute(status->refreshInternal(batchId,request));}
    private int refreshInternal(String batchId,HttpServletRequest r){
        jdbc.queryForObject("select ID from DYN_SJ_COMP_BATCH where ID=? for update",String.class,batchId);
        String ruleVersion=text(batch(batchId,r).get("RULE_VERSION"));
        String scope=permission.parties(r);
        List<Map<String,Object>> roster=jdbc.queryForList("select distinct m.USER_ID,m.PARTY_ID,u.LOGIN_NAME EMPLOYEE_CODE,u.NAME MEMBER_NAME,o.PARTY_NAME,p.LOOKUP_NAME POST_NAME from PARTY_ORGAN_MEMBER m join SYS_USER u on u.ID=m.USER_ID join PARTY_ORGANIZATION o on o.ID=m.PARTY_ID join SYS_LOOKUP_V p on p.LOOKUP_CODE=m.USER_POST and p.LOOKUP_TYPE='PARTY_POST' and p.SYS_APPLICATION_ID='1' where nvl(m.VALID_FLAG,'1')='1' and p.LOOKUP_NAME in ('党支部书记','支部书记','党委书记','党总支书记','党总支部书记','总支书记','书记') and m.PARTY_ID in ("+scope+") order by o.PARTY_NAME,u.NAME,m.USER_ID");
        int added=0;
        for(Map<String,Object> row:roster){
            int n=jdbc.update("insert into DYN_SJ_COMP_SCORE (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,BATCH_ID,USER_ID,PARTY_ID,EMPLOYEE_CODE,MEMBER_NAME,PARTY_NAME,POST_NAME,RULE_VERSION) select ?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?,? from dual where not exists (select 1 from DYN_SJ_COMP_SCORE where BATCH_ID=? and USER_ID=? and PARTY_ID=?)",UUID.randomUUID().toString(),user(r),user(r),SessionHelper.getClientIp(r),SessionHelper.getCurrentOrgIdentity(r),SessionHelper.getCurrentDeptId(r),batchId,row.get("USER_ID"),row.get("PARTY_ID"),row.get("EMPLOYEE_CODE"),row.get("MEMBER_NAME"),row.get("PARTY_NAME"),row.get("POST_NAME"),ruleVersion,batchId,row.get("USER_ID"),row.get("PARTY_ID"));
            added+=n;
        }
        return added;
    }
    public List<Map<String,Object>> rows(String batchId,HttpServletRequest r){
        return rows(batchId,r,false);
    }
    private List<Map<String,Object>> rows(String batchId,HttpServletRequest r,boolean overview){
        Model model=rule(text(batch(batchId,r).get("RULE_VERSION")));List<Map<String,Object>> rows=jdbc.queryForList("select * from DYN_SJ_COMP_SCORE where BATCH_ID=? and PARTY_ID in ("+permission.parties(r)+") order by CREATION_DATE,PARTY_NAME,MEMBER_NAME,ID",batchId);
        for(Map<String,Object> row:rows)result(row,model,overview);return rows;
    }
    public Map<String,Object> overview(String batchId,HttpServletRequest r){
        List<Map<String,Object>> rows=rows(batchId,r,true);Map<String,Object> out=summary(rows,rule(text(batch(batchId,r).get("RULE_VERSION"))));List<Map<String,Object>> people=new ArrayList<Map<String,Object>>();
        int reportCompleted=0;
        for(Map<String,Object> row:rows){
            Map<String,Object> person=new LinkedHashMap<String,Object>();
            for(String key:new String[]{"ID","MEMBER_NAME","PARTY_NAME"})person.put(key,row.get(key));
            boolean complete=((Model)row.get("rule")).legacy?Arrays.stream(FIELDS).allMatch(field->row.get(field)!=null):Boolean.TRUE.equals(row.get("complete"));
            person.put("complete",complete);
            if(complete)reportCompleted++;
            people.add(person);
        }
        out.put("peopleOptions",people);out.put("reportCompleted",reportCompleted);return out;
    }
    public Map<String,Object> list(String batchId,String keyword,String level,int page,int size,HttpServletRequest r,boolean overview){
        List<Map<String,Object>> found=new ArrayList<Map<String,Object>>();
        for(Map<String,Object> row:rows(batchId,r,overview))if((text(keyword).isEmpty()||(text(row.get("MEMBER_NAME"))+" "+text(row.get("PARTY_NAME"))+" "+text(row.get("EMPLOYEE_CODE"))).contains(keyword.trim()))&&(text(level).isEmpty()||level.equals(row.get("level"))))found.add(row);
        int length=Math.max(1,Math.min(100,size)),current=Math.max(1,page),start=(int)Math.min(found.size(),((long)current-1)*length);
        Map<String,Object> out=new LinkedHashMap<String,Object>();out.put("rows",new ArrayList<Map<String,Object>>(found.subList(start,Math.min(found.size(),start+length))));out.put("total",found.size());out.put("page",current);out.put("size",length);return out;
    }
    public Map<String,Object> detail(String id,HttpServletRequest r){
        List<Map<String,Object>> rows=jdbc.queryForList("select * from DYN_SJ_COMP_SCORE where ID=? and PARTY_ID in ("+permission.parties(r)+")",id);require(rows.size()==1,"记录不存在或不在当前数据范围内");Map<String,Object> row=rows.get(0);return result(row,rule(text(batch(text(row.get("BATCH_ID")),r).get("RULE_VERSION"))));
    }
    private long version(Object value){try{return Long.parseLong(text(value));}catch(Exception ex){throw new IllegalArgumentException("版本信息缺失，请刷新后重试");}}
    public int deleteScore(String batchId,String id,String recordVersion,HttpServletRequest r){
        Map<String,Object> row=new HashMap<String,Object>();row.put("id",id);row.put("version",recordVersion);
        return deleteScores(batchId,Collections.singletonList(row),r);
    }
    public int deleteScores(String batchId,List<Map<String,Object>> rows,HttpServletRequest r){
        batch(batchId,r);
        require(rows!=null&&!rows.isEmpty(),"请选择要删除的测评记录");
        String sql="delete from DYN_SJ_COMP_SCORE where ID=? and BATCH_ID=? and VERSION=? and PARTY_ID in ("+permission.parties(r)+")";
        return tx().execute(status->{
            Set<String> ids=new HashSet<String>();
            for(Map<String,Object> row:rows){
                require(row!=null&&!text(row.get("id")).isEmpty(),"缺少测评记录编号");
                String id=text(row.get("id"));
                require(ids.add(id),"选择的测评记录重复，请刷新后重试");
                int deleted=jdbc.update(sql,id,batchId,version(row.get("version")));
                require(deleted==1,"记录已变更或不在当前数据范围内，请刷新后重试");
            }
            return ids.size();
        });
    }
    public int save(String batchId,List<Map<String,Object>> changes,HttpServletRequest r){
        boolean legacy=VERSION.equals(batch(batchId,r).get("RULE_VERSION"));require(changes!=null&&!changes.isEmpty(),"没有需要保存的修改");
        return tx().execute(status->{Set<String> ids=new HashSet<String>();for(Map<String,Object> change:changes){String id=text(change.get("id"));require(ids.add(id),"保存数据包含重复记录");update(batchId,id,change,legacy,r);}return changes.size();});
    }
    private void update(String batchId,String id,Map<String,Object> data,boolean legacy,HttpServletRequest r){
        List<Object> params=new ArrayList<Object>();
        int count=legacy?FIELDS.length:3;
        for(int i=0;i<count;i++)try{params.add(score(data.get(FIELDS[i])));}catch(IllegalArgumentException ex){throw new IllegalArgumentException(LABELS[i]+"："+ex.getMessage());}
        String extra=legacy?",SATISFACTION_SCORE=?,ACTIVITY_SCORE=?":"";
        Collections.addAll(params,user(r),SessionHelper.getClientIp(r),id,batchId,version(data.get("version")));
        int n=jdbc.update("update DYN_SJ_COMP_SCORE set THEORY_SCORE=?,BUSINESS_SCORE=?,INTERVIEW_SCORE=?"+extra+",LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1 where ID=? and BATCH_ID=? and VERSION=? and PARTY_ID in ("+permission.parties(r)+")",params.toArray());
        require(n==1,"记录已修改或不在当前数据范围内，请刷新后重试；本次修改未保存");
    }
    public Map<String,Object> importFile(String batchId,InputStream stream,String filename,HttpServletRequest request)throws Exception{
        List<Map<String,Object>> visible=rows(batchId,request);
        boolean legacy=VERSION.equals(batch(batchId,request).get("RULE_VERSION"));
        List<CompetencyExcel.ImportRow> imported;
        try{imported=CompetencyExcel.read(stream,legacy);}catch(Exception ex){String error=UUID.randomUUID().toString();LOG.error("书记胜任力导入失败 errorId="+error+", file="+text(filename).replaceAll("[\\r\\n]","_"),ex);throw new IllegalArgumentException((ex instanceof IllegalArgumentException?ex.getMessage():"工作簿无法读取")+"；错误编号："+error);}
        List<Map<String,Object>> results=new ArrayList<Map<String,Object>>();Set<String> seen=new HashSet<String>();int success=0;
        for(CompetencyExcel.ImportRow line:imported){Map<String,Object> result=new LinkedHashMap<String,Object>();result.put("row",line.number);
            try{
                require(line.error==null,line.error);
                Map<String,Object> matched=match(line,visible,request);String id=text(matched.get("ID"));require(seen.add(id),"同一文件人员与党组织组合重复");
                Map<String,Object> change=new LinkedHashMap<String,Object>();change.put("id",id);change.put("version",line.version.isEmpty()?matched.get("VERSION"):line.version);
                for(int i=0;i<line.scores.length;i++)change.put(FIELDS[i],line.scores[i]);
                tx().execute(status->{update(batchId,id,change,legacy,request);return null;});result.put("success",true);result.put("id",id);success++;
            }catch(Exception ex){result.put("success",false);if(ex instanceof IllegalArgumentException)result.put("message",ex.getMessage());else{String error=UUID.randomUUID().toString();LOG.error("书记胜任力导入行错误 errorId="+error+", file="+text(filename).replaceAll("[\\r\\n]","_")+", row="+line.number,ex);result.put("message","导入异常，错误编号："+error);}}
            results.add(result);
        }
        Map<String,Object> out=new LinkedHashMap<String,Object>();out.put("successCount",success);out.put("failureCount",results.size()-success);out.put("results",results);return out;
    }
    private Map<String,Object> match(CompetencyExcel.ImportRow line,List<Map<String,Object>> visible,HttpServletRequest r){
        String uid=line.userId,pid=line.partyId;
        require(uid.isEmpty()==pid.isEmpty(),"人员ID与PARTY_ID须同时提供，或同时留空后使用工号及党组织名称匹配");
        if(uid.isEmpty()){
            require(!line.code.isEmpty(),"工号为空，无法匹配人员");require(!line.partyName.isEmpty(),"党组织名称为空");
            List<String> parties=jdbc.queryForList("select ID from PARTY_ORGANIZATION where PARTY_NAME=?",String.class,line.partyName);
            require(parties.size()==1,parties.isEmpty()?"党组织名称未匹配到系统组织":"党组织名称重复，请使用下载模板中的PARTY_ID");pid=parties.get(0);
            List<String> users=jdbc.queryForList("select ID from SYS_USER where LOGIN_NAME=?",String.class,line.code);require(users.size()==1,users.isEmpty()?"工号未匹配到平台人员":"工号匹配到多个人员");uid=users.get(0);
        }
        List<Map<String,Object>> matches=new ArrayList<Map<String,Object>>();for(Map<String,Object> row:visible)if(uid.equals(text(row.get("USER_ID")))&&pid.equals(text(row.get("PARTY_ID"))))matches.add(row);
        require(matches.size()==1,"人员与党组织未匹配到本批次可见记录，请核对名单或刷新人员");Map<String,Object> row=matches.get(0);
        require(!line.name.isEmpty()&&line.name.equals(text(row.get("MEMBER_NAME"))),"姓名与本批次人员不一致");
        require(line.code.isEmpty()||line.code.equals(text(row.get("EMPLOYEE_CODE"))),"工号与本批次人员不一致");
        require(line.partyName.isEmpty()||line.partyName.equals(text(row.get("PARTY_NAME"))),"党组织名称与本批次记录不一致");return row;
    }
}
