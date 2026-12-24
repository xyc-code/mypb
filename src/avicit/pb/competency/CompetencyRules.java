package avicit.pb.competency;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Batch-specific scoring shared by page APIs and all exports. */
public final class CompetencyRules {
    public static final String VERSION = "NINE_V1";
    public static final String EXAMPLE_VERSION = "EIGHT_EXAMPLE_V2";
    public static final String DEFINITION = "三懂：懂政策、懂业务、懂管理；三会：会沟通、会协调、会执行；三过硬：政治过硬、作风过硬、能力过硬。";
    public static final String[] EIGHT_DIMENSIONS = {"政治引领能力","党务实操能力","融入业务能力","群众工作能力","组织动员能力","统筹协调能力","风险管控能力","创新攻坚能力"};
    public static final String[] EIGHT_LEVELS = {"优秀","合格","基本合格","不合格"};
    public static final String[] LEGACY_LEVELS = {"胜任","基本胜任","不胜任"};
    public static final String EXAMPLE_WEIGHTS = "[[40,0,40,20,0],[40,60,0,0,0],[0,40,30,0,30],[0,0,40,60,0],[0,30,0,30,40],[0,0,60,0,40],[40,30,30,0,0],[0,0,50,0,50]]";
    private static final String[][] EIGHT_ACTIONS = {
        {"围绕党的政策和政治要求开展学习。","结合支部工作练习政策解读和贯彻落实。","通过后续理论、面试及群众反馈检验成效。"},
        {"梳理党务制度和常用业务流程。","针对业务考核薄弱项开展实操训练。","结合理论考试和日常工作复盘提升效果。"},
        {"找准党建工作与中心业务的结合点。","结合实际任务开展业务实践。","通过业务考核和面试检验成效。"},
        {"了解党员群众诉求，梳理沟通难点。","开展谈心谈话，改进沟通和服务方式。","结合面试及群众反馈持续改进。"},
        {"围绕重点任务明确组织动员目标。","结合业务工作调动党员参与。","结合业务考核和党员反馈复盘效果。"},
        {"梳理跨岗位协作中的协调事项。","通过实际任务练习统筹安排。","结合面试和工作反馈检查协调成效。"},
        {"学习政策制度，梳理履职风险点。","结合实际案例练习风险识别和应对。","通过理论、业务考核和面试复盘改进效果。"},
        {"梳理工作难题，明确创新攻坚方向。","在工作中尝试解决实际问题。","通过面试和工作复盘总结可复用方法。"}
    };
    public static final class Model {
        public final String id, name;
        public final long version;
        public final boolean legacy;
        public final BigDecimal[][] weights;
        public final String[] dimensionNames, levelNames;
        public Model(String id,String name,long version,BigDecimal[][] weights) {
            this.id=id;this.name=name;this.version=version;this.legacy=VERSION.equals(id);this.weights=weights;
            this.dimensionNames=legacy?DIMENSIONS:EIGHT_DIMENSIONS;this.levelNames=legacy?LEGACY_LEVELS:EIGHT_LEVELS;
        }
    }
    public static Model legacy() { return new Model(VERSION,"原九维规则",0,null); }
    public static int scoreCount(Model model) { return model.legacy?FIELDS.length:3; }
    public static BigDecimal[][] weights(List<? extends List<?>> input) {
        require(input!=null&&input.size()==8,"权重配置须包含8个能力维度");
        // Existing batch snapshots retain the original five columns.
        int count=input.get(0)==null?0:input.get(0).size();
        require(count==3||count==FIELDS.length,"每个能力维度须配置3类测评权重");
        BigDecimal[][] out=new BigDecimal[8][count];
        for(int i=0;i<8;i++) {
            require(input.get(i)!=null&&input.get(i).size()==count,EIGHT_DIMENSIONS[i]+"须配置"+count+"类测评权重");
            BigDecimal sum=BigDecimal.ZERO;
            for(int j=0;j<count;j++) {out[i][j]=score(input.get(i).get(j));require(out[i][j]!=null,EIGHT_DIMENSIONS[i]+"的权重不能为空（无占比请填0）");sum=sum.add(out[i][j]);}
            require(sum.compareTo(new BigDecimal("100"))==0,EIGHT_DIMENSIONS[i]+"的测评权重之和须为100%");
        }
        return out;
    }
    public static final String[] FIELDS = {"THEORY_SCORE", "BUSINESS_SCORE", "INTERVIEW_SCORE", "SATISFACTION_SCORE", "ACTIVITY_SCORE"};
    public static final String[] LABELS = {"理论考试", "业务考核", "面试成绩", "满意度测评", "特色活动"};
    public static final String[] DIMENSIONS = {"懂政策", "懂党建", "懂理论", "会思想工作", "会解决实际问题", "会带队伍", "政治过硬", "本领过硬", "作风过硬"};
    public static final int[] SOURCES = {0,1,0,2,1,4,3,1,3};
    private static final String[][] ACTIONS = {
        {"梳理近期重点政策，将政策要求与支部具体工作对应。", "结合实际案例开展政策运用交流。", "对照后续测评检验学习成效。"},
        {"梳理组织生活、党员教育等常用党务流程。", "针对薄弱业务开展案例演练与经验交流。", "用实际工作记录检查改进效果。"},
        {"围绕重点理论内容开展系统学习。", "把理论学习与支部实际工作结合研讨。", "总结学习重点并持续检验运用效果。"},
        {"开展谈心谈话，了解党员思想动态，记录重点诉求。", "在改革、考核、评优等节点提前沟通疏导。", "参加思想工作方法交流，结合实际案例复盘成效。"},
        {"收集支部工作中的实际问题，分析问题表现与原因。", "开展案例复盘，形成可执行的解决办法。", "回访已处理问题，跟踪措施实际成效。"},
        {"围绕重点工作明确团队任务和分工。", "定期沟通进展，及时协调成员遇到的困难。", "结合特色活动复盘组织过程，积累带队经验。"},
        {"结合岗位职责学习政治要求。", "对照党员群众反馈梳理履职改进方向。", "在日常工作和后续测评中检验改进成效。"},
        {"对照业务考核补强薄弱知识和实务技能。", "结合重点任务开展实践锻炼。", "与业务骨干交流方法，检验学习成果。"},
        {"结合满意度反馈识别工作作风改进点。", "加强联系服务，及时回应党员群众诉求。", "回访改进效果，持续提升工作实效。"}
    };
    private CompetencyRules() { }
    public static String suggestion(int index) { return suggestion(legacy(),index); }
    public static String suggestion(Model model,int index) { return String.join(" ", (model.legacy?ACTIONS:EIGHT_ACTIONS)[index]); }
    public static String dimensionLabel(BigDecimal n) { return n.compareTo(new BigDecimal("95"))>=0?"优势":n.compareTo(new BigDecimal("90"))>=0?"待提升":"短板"; }
    public static String level(Model model,BigDecimal n) { return model.legacy?level(n):n.compareTo(new BigDecimal("95"))>=0?"优秀":n.compareTo(new BigDecimal("90"))>=0?"合格":n.compareTo(new BigDecimal("85"))>=0?"基本合格":"不合格"; }
    public static String scoringText(Model model) { return model.legacy?"综合分＝理论×30%＋业务×40%＋面试×30%。95分及以上胜任，85至不足95分基本胜任，低于85分不胜任。":"各维度按理论、业务、面试三项权重比例折算，综合分取有得分维度的平均值，均保留两位小数。综合分：≥95优秀，≥90合格，≥85基本合格，＜85不合格。维度标签：≥95优势，≥90待提升，＜90短板。"; }
    public static void require(boolean ok, String message) { if (!ok) throw new IllegalArgumentException(message); }
    public static String text(Object value) { return value == null ? "" : value.toString().trim(); }
    public static BigDecimal score(Object value) {
        if (text(value).isEmpty()) return null;
        try {
            BigDecimal n = new BigDecimal(text(value));
            require(n.compareTo(BigDecimal.ZERO) >= 0 && n.compareTo(new BigDecimal("100")) <= 0, "成绩须为0—100分");
            require(n.stripTrailingZeros().scale() <= 2, "成绩最多保留两位小数");
            return n.setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) { throw new IllegalArgumentException("成绩须为数字"); }
    }
    public static BigDecimal mean(List<BigDecimal> values) {
        if (values.isEmpty()) return null;
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal n : values) sum = sum.add(n);
        return sum.divide(new BigDecimal(values.size()), 2, RoundingMode.HALF_UP);
    }
    public static String level(BigDecimal n) { return n.compareTo(new BigDecimal("95")) >= 0 ? "胜任" : n.compareTo(new BigDecimal("85")) >= 0 ? "基本胜任" : "不胜任"; }
    public static String format(Object n) { return n == null ? "—" : new BigDecimal(n.toString()).setScale(2, RoundingMode.HALF_UP).toPlainString(); }
    public static Map<String, Object> result(Map<String, Object> row) { return result(row,legacy()); }
    public static Map<String, Object> result(Map<String, Object> row,Model model) {
        return result(row,model,false);
    }
    public static Map<String, Object> result(Map<String, Object> row,Model model,boolean overview) {
        row.put("rule",model);
        BigDecimal[] s = new BigDecimal[overview?3:scoreCount(model)]; boolean complete = true;
        for (int i=0;i<s.length;i++) { s[i]=score(row.get(FIELDS[i])); complete &= s[i]!=null; }
        row.put("complete", complete);row.put("dimensionLabels",Collections.emptyList());
        row.put("total", null); row.put("level", "待录齐"); row.put("dimensions", Collections.emptyList()); row.put("blocks", Collections.emptyList());
        row.put("weakIndex", null); row.put("advantages", Collections.emptyList()); row.put("suggestions", Collections.emptyList());
        if (!complete) return row;
        BigDecimal legacyTotal=s[0].multiply(new BigDecimal("0.3")).add(s[1].multiply(new BigDecimal("0.4"))).add(s[2].multiply(new BigDecimal("0.3"))).setScale(2,RoundingMode.HALF_UP);
        List<BigDecimal> dims=new ArrayList<BigDecimal>();
        if(model.legacy)for (int source:SOURCES) dims.add(source<s.length?s[source]:null);
        else for(BigDecimal[] weights:model.weights) {
            BigDecimal sum=BigDecimal.ZERO, weightSum=BigDecimal.ZERO;
            for(int j=0;j<s.length;j++) {
                sum=sum.add(s[j].multiply(weights[j]));
                weightSum=weightSum.add(weights[j]);
            }
            dims.add(weightSum.signum()==0?null:sum.divide(weightSum,2,RoundingMode.HALF_UP));
        }
        BigDecimal total=model.legacy?legacyTotal:mean(scored(dims));
        if(total==null) { row.put("complete",false);row.put("level","无核算权重");return row; }
        List<String> tags=new ArrayList<String>();for(BigDecimal dim:dims)tags.add(dim==null?null:dimensionLabel(dim));row.put("dimensionLabels",tags);
        List<BigDecimal> blocks=new ArrayList<BigDecimal>();
        if(model.legacy)for (int i=0;i<3;i++) blocks.add(mean(scored(dims.subList(i*3,i*3+3))));
        List<Integer> order=new ArrayList<Integer>(); for(int i=0;i<dims.size();i++) if(dims.get(i)!=null)order.add(i);
        Collections.sort(order,(a,b)->dims.get(b).compareTo(dims.get(a)));
        int weak=Collections.min(order,Comparator.<Integer,BigDecimal>comparing(dims::get).thenComparingInt(Integer::intValue));
        row.put("total",total); row.put("level",level(model,total)); row.put("dimensions",dims); row.put("blocks",blocks);
        row.put("weakIndex",weak);
        if(!model.legacy)order.removeIf(i->dims.get(i).compareTo(new BigDecimal("95"))<0);
        row.put("advantages",new ArrayList<Integer>(order.subList(0,Math.min(3,order.size())))); row.put("suggestions",Arrays.asList((model.legacy?ACTIONS:EIGHT_ACTIONS)[weak]));
        return row;
    }
    private static List<BigDecimal> scored(List<BigDecimal> values) {
        List<BigDecimal> scores=new ArrayList<BigDecimal>(values);
        scores.removeIf(Objects::isNull);
        return scores;
    }
    @SuppressWarnings("unchecked")
    public static Map<String,Object> summary(List<Map<String,Object>> rows) { return summary(rows,rows.isEmpty()?legacy():(Model)rows.get(0).get("rule")); }
    @SuppressWarnings("unchecked")
    public static Map<String,Object> summary(List<Map<String,Object>> rows,Model model) {
        Map<String,Object> out=new LinkedHashMap<String,Object>(); Set<String> users=new HashSet<String>();
        List<Map<String,Object>> complete=new ArrayList<Map<String,Object>>(); List<BigDecimal> totals=new ArrayList<BigDecimal>();
        int[] counts=new int[model.levelNames.length];
        for(Map<String,Object> row:rows) {
            users.add(text(row.get("USER_ID")));
            if(Boolean.TRUE.equals(row.get("complete"))) { complete.add(row); BigDecimal n=(BigDecimal)row.get("total"); totals.add(n); counts[Arrays.asList(model.levelNames).indexOf(level(model,n))]++; }
        }
        out.put("rule",model);out.put("people",users.size()); out.put("records",rows.size()); out.put("completed",complete.size()); out.put("counts",counts); out.put("mean",mean(totals));
        out.put("min",totals.isEmpty()?null:Collections.min(totals)); out.put("max",totals.isEmpty()?null:Collections.max(totals));
        List<BigDecimal> means=new ArrayList<BigDecimal>(),mins=new ArrayList<BigDecimal>(),maxs=new ArrayList<BigDecimal>();
        for(int i=0;i<model.dimensionNames.length&&!complete.isEmpty();i++) {
            List<BigDecimal> values=new ArrayList<BigDecimal>();
            for(Map<String,Object> row:complete) {
                BigDecimal value=((List<BigDecimal>)row.get("dimensions")).get(i);
                if(value!=null)values.add(value);
            }
            means.add(mean(values));mins.add(values.isEmpty()?null:Collections.min(values));maxs.add(values.isEmpty()?null:Collections.max(values));
        }
        out.put("dimensions",means);out.put("minDimensions",mins);out.put("maxDimensions",maxs);
        List<BigDecimal> bs=new ArrayList<BigDecimal>();
        // Average raw dimensions across records, rounding once at the board level.
        for(int i=0;model.legacy&&i<3&&!complete.isEmpty();i++){List<BigDecimal> values=new ArrayList<BigDecimal>();for(Map<String,Object> row:complete)values.addAll(((List<BigDecimal>)row.get("dimensions")).subList(i*3,i*3+3));bs.add(mean(scored(values)));}
        out.put("blocks",bs);
        List<Integer> weak=new ArrayList<Integer>();for(int i=0;i<means.size();i++)if(means.get(i)!=null&&means.get(i).compareTo(new BigDecimal("90"))<0)weak.add(i);
        Collections.sort(weak,(a,b)->means.get(a).compareTo(means.get(b)));out.put("weakDimensions",new ArrayList<Integer>(weak.subList(0,Math.min(3,weak.size()))));
        return out;
    }
}
