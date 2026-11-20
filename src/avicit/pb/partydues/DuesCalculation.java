package avicit.pb.partydues;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import static avicit.pb.partydues.DuesExcel.*;

public final class DuesCalculation {
    private DuesCalculation() { }

    public static void calculate(Map<String, Object> item) {
        require(item != null, "明细数据无效");
        BigDecimal base = BigDecimal.ZERO;
        for (int i = 0; i < AMOUNTS.length; i++) {
            BigDecimal value = amount(item.get(AMOUNTS[i]), HEADERS[i + 4]);
            if (value != null) base = i < 4 ? base.add(value) : base.subtract(value);
        }
        BigDecimal annuity = amount(item.get("ENTERPRISE_ANNUITY"), "企业年金");
        if (annuity == null) annuity = BigDecimal.ZERO;
        BigDecimal taxBase = base.add(annuity).subtract(annuity.min(new BigDecimal("675.42"))).subtract(new BigDecimal("5000"));
        BigDecimal tax = incomeTax(taxBase);
        base = base.subtract(tax);
        String rate = base.compareTo(new BigDecimal("3000")) <= 0 ? "0.005"
                : base.compareTo(new BigDecimal("5000")) <= 0 ? "0.01"
                : base.compareTo(new BigDecimal("10000")) <= 0 ? "0.015" : "0.02";
        BigDecimal payable = base.multiply(new BigDecimal(rate));
        item.put("TAX_BASE", amount(taxBase, "扣税基数"));
        item.put("INCOME_TAX", tax);
        item.put("DUES_BASE", amount(base, "党费基数"));
        // Keep the payable amount to cents; ROUNDUP still uses the unrounded product.
        item.put("PAYABLE_DUES", amount(payable.setScale(2, RoundingMode.HALF_UP), "上交党费"));
        item.put("ACTUAL_DUES", amount(payable.setScale(1, RoundingMode.UP), "实交党费"));
    }

    private static BigDecimal incomeTax(BigDecimal base) {
        if (base.signum() < 0) return BigDecimal.ZERO;
        String[][] bands = {{"3000", "0.03", "0"}, {"12000", "0.1", "210"},
                {"25000", "0.2", "1410"}, {"35000", "0.25", "2660"}, {"55000", "0.3", "4410"},
                {"80000", "0.35", "7160"}};
        for (String[] band : bands) {
            if (base.compareTo(new BigDecimal(band[0])) < 0)
                return base.multiply(new BigDecimal(band[1])).subtract(new BigDecimal(band[2])).setScale(2, RoundingMode.HALF_UP);
        }
        return base.multiply(new BigDecimal("0.45")).subtract(new BigDecimal("15160")).setScale(2, RoundingMode.HALF_UP);
    }
}
