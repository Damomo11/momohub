package dev.momohub.ui;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public record ConfigForm(List<Section> sections) {
    public ConfigForm {
        sections=List.copyOf(sections);
        if(sections.isEmpty() || sections.size()>8) throw new IllegalArgumentException("Expected one to eight sections");
    }
    /** Read a single value from a pristine form, without changing sibling options. */
    public static void reset(Row row,Row original) {
        if(row instanceof Toggle t && original instanceof Toggle d) t.set.accept(d.get.getAsBoolean());
        else if(row instanceof Numeric n && original instanceof Numeric d) n.set.accept(d.get.getAsInt());
        else if(row instanceof Choice c && original instanceof Choice d) c.set.accept(d.get.getAsInt());
        else if(row instanceof MultiChoice c && original instanceof MultiChoice d) c.set.accept(d.get.get());
        else if(row instanceof Trash t && original instanceof Trash d) t.set.accept(d.get.get());
        else if(row instanceof TextList l && original instanceof TextList d) l.set.accept(d.get.get());
        else if(row instanceof Text t && original instanceof Text d) t.set.accept(d.get.get());
    }
    public record Section(String title,Supplier<List<Row>> source) {
        public Section(String title,List<Row> rows) { this(title,fixed(rows)); }
        private static Supplier<List<Row>> fixed(List<Row> rows) {
            var copy=List.copyOf(rows);
            return ()->copy;
        }
        public List<Row> rows() { return source.get(); }
    }
    public sealed interface Row permits Toggle,Numeric,Key,Choice,MultiChoice,TextList,Trash,Text,Actions,Trial,Pair {
        String label();
    }
    public record Pair(Row left,Row right) implements Row {
        public String label() { return left.label(); }
    }
    public record Action(String title,Runnable run) {}
    public record Actions(String label,List<Action> buttons) implements Row {}
    public record Trial(String label,Supplier<String> sample,java.util.function.Function<String,List<String>> preview) implements Row {}
    public record Toggle(String label,BooleanSupplier get,Consumer<Boolean> set) implements Row {}
    public record Key(String label,String binding) implements Row {}
    public record Numeric(String label,String unit,int min,int max,int perUnit,boolean slider,
                          IntSupplier get,IntConsumer set,Action action) implements Row {
        public Numeric(String label,String unit,int min,int max,int perUnit,boolean slider,
                       IntSupplier get,IntConsumer set) {
            this(label,unit,min,max,perUnit,slider,get,set,null);
        }
        int sliderX() { return action==null?461:347; }
        int fieldX() { return sliderX()+159; }
        public Numeric {
            if(perUnit<1 || min>=max) throw new IllegalArgumentException("Invalid numeric range or scale");
        }
        public String text() { return BigDecimal.valueOf(get.getAsInt())
            .divide(BigDecimal.valueOf(perUnit),MathContext.DECIMAL64).stripTrailingZeros().toPlainString(); }
        public int parse(String input) {
            BigDecimal scaled=new BigDecimal(input.strip().replace(',','.')).multiply(BigDecimal.valueOf(perUnit));
            return scaled.max(BigDecimal.valueOf(min)).min(BigDecimal.valueOf(max))
                .setScale(0,RoundingMode.HALF_UP).intValueExact();
        }
    }
    public record Choice(String label,List<String> labels,IntSupplier get,IntConsumer set) implements Row {}
    public record MultiChoice(String label,List<String> labels,Supplier<Set<Integer>> get,
                              Consumer<Set<Integer>> set) implements Row {}
    public record Trash(String label,Supplier<List<String>> get,Consumer<List<String>> set) implements Row {}
    public record TextList(String label,Supplier<List<String>> get,Consumer<List<String>> set,
                           java.util.function.Function<String,String> validate) implements Row {
        public TextList(String label,Supplier<List<String>> get,Consumer<List<String>> set) {
            this(label,get,set,value->null);
        }
    }
    public record Text(String label,Supplier<String> get,Consumer<String> set,
                       java.util.function.Function<String,String> validate) implements Row {
        public Text(String label,Supplier<String> get,Consumer<String> set) {
            this(label,get,set,value->null);
        }
    }
}
