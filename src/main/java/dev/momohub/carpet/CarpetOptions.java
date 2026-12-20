package dev.momohub.carpet;

import java.util.EnumMap;

public final class CarpetOptions {
    public enum Value {
        COLUMNS("打印范围",2,1,64), REACH("打印·放置范围(格)",4,1,128),
        BATCH("打印·数量(每tick)",5,1,16), SUPPLY("额外补货量",32,0,64),
        BETWEEN_MAPS("暂停时间(tick)",200,0,2000), ACTION("延迟",5,0,40),
        RETRY("打印·放置超时",20,0,100), RESTART("重启延时(秒)",2,1,200);

        public final int initial,min,max;
        Value(String oldName,int initial,int min,int max) {
            this.initial=initial;
            this.min=min;
            this.max=max;
        }
    }

    private EnumMap<Value,Integer> numbers=new EnumMap<>(Value.class);
    public boolean nameMaps=true;
    public boolean nearest=true;
    public boolean followWalking;

    public int get(Value value) {
        Integer stored=numbers==null?null:numbers.get(value);
        return stored==null?value.initial:Math.clamp(stored,value.min,value.max);
    }
    public void set(Value value,int amount) {
        if(numbers==null) numbers=new EnumMap<>(Value.class);
        numbers.put(value,Math.clamp(amount,value.min,value.max));
    }
}
