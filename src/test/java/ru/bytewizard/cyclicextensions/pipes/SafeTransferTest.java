package ru.bytewizard.cyclicextensions.pipes;

import java.util.Random;

public final class SafeTransferTest {
    record Stack(int type,int count) {}
    static final Stack EMPTY=new Stack(0,0);
    static final SafeTransfer.Stacks<Stack> OPS=new SafeTransfer.Stacks<>() {
        public int count(Stack s){return s.count;}
        public int limit(Stack s){return 64;}
        public Stack withCount(Stack s,int n){return n==0?EMPTY:new Stack(s.type,n);}
        public boolean same(Stack a,Stack b){return a.type==b.type;}
    };
    static final class Inv implements SafeTransfer.Port<Stack> {
        final Stack[] slots;
        boolean rejectActual;
        Inv(int n){slots=new Stack[n];java.util.Arrays.fill(slots,EMPTY);}
        public int slots(){return slots.length;}
        public Stack extract(int i,int amount,boolean simulate){
            Stack s=slots[i];int n=Math.min(s.count,amount);
            if(!simulate)slots[i]=OPS.withCount(s,s.count-n);
            return OPS.withCount(s,n);
        }
        public Stack insert(int i,Stack s,boolean simulate){
            Stack old=slots[i];
            if((rejectActual&&!simulate)||(old.count>0&&old.type!=s.type))return s;
            int n=Math.min(64-old.count,s.count);
            if(!simulate&&n>0)slots[i]=new Stack(s.type,old.count+n);
            return OPS.withCount(s,s.count-n);
        }
        int count(int type){int sum=0;for(Stack s:slots)if(s.type==type)sum+=s.count;return sum;}
    }
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    static int move(Inv a,Inv b,int n,int filter){return SafeTransfer.move(a,b,n,OPS,s->filter==0||s.type==filter,s->{throw new AssertionError("Unexpected overflow");});}
    public static void main(String[] args){
        Inv src=new Inv(16),dst=new Inv(16);
        for(int i=0;i<16;i++)src.slots[i]=new Stack(1,64);
        check(move(src,dst,512,1)==512,"512 per tick");
        check(src.count(1)==512&&dst.count(1)==512,"bulk accounting");
        check(move(src,dst,512,2)==0,"filter");
        dst.rejectActual=true;
        check(move(src,dst,512,1)==0&&src.count(1)==512,"recover refused actual insert");
        dst.rejectActual=false;
        check(move(src,dst,512,1)==512,"fill buffer");
        check(move(dst,src,512,1)==512,"reverse after room");
        Random r=new Random(31);
        for(int trial=0;trial<10000;trial++){
            Inv a=new Inv(16),b=new Inv(16);
            for(Inv inv:new Inv[]{a,b})for(int i=0;i<inv.slots();i++){
                int count=r.nextInt(65); inv.slots[i]=count==0?EMPTY:new Stack(1+r.nextInt(3),count);
            }
            int[] totals=new int[4];for(int t=1;t<=3;t++)totals[t]=a.count(t)+b.count(t);
            int budget=1+r.nextInt(1024),filter=r.nextInt(4);
            int old=0;for(int t=1;t<=3;t++)old+=b.count(t);
            int moved=move(a,b,budget,filter);
            int now=0;for(int t=1;t<=3;t++){check(a.count(t)+b.count(t)==totals[t],"conservation");now+=b.count(t);}
            check(moved<=budget&&moved==now-old,"budget/accounting");
        }
        System.out.println("SafeTransfer: bulk, filter, refusal recovery and 10000 randomized conservation checks passed");
    }
}
