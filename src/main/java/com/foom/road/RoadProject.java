package com.foom.road;

import com.foom.economy.FoomEconomy;
import com.foom.road.RoadNetwork.Road;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** One shared ledger per undirected edge. A survey fixes the quote before any deposits. */
public final class RoadProject {
    private final int[] required = new int[4];
    private final int[] paid = new int[4];
    UUID worker, customer, origin;
    Vec3 position;
    String pause = "";
    int checked, audit, detours, failures;
    boolean blocked;
    boolean notifyCustomer;

    void quote(Road road, int bridges) {
        if(road.plan!=null){System.arraycopy(road.plan.estimate(),0,required,0,4);return;}
        int length = road.points().size();
        int grades = 0;
        for (int i = 1; i < length; i++)
            grades += Math.abs(road.points().get(i).getY() - road.points().get(i - 1).getY());
        required[0] = (length - bridges + 1) / 2;
        required[1] = (length + 7) / 8 + grades;
        required[2] = (length + 31) / 32 + bridges;
        required[3] = 5 + (length + 9) / 10 + grades + 2 * bridges + road.preparation.cardinality();
    }

    private static boolean accepts(int slot, ItemStack stack) {
        return switch (slot) {
            case 0 -> stack.is(Items.COBBLESTONE);
            case 1 -> stack.is(Items.DIRT);
            case 2 -> stack.is(ItemTags.LOGS);
            case 3 -> stack.is(FoomEconomy.FOOM_COIN.get());
            default -> false;
        };
    }

    boolean committed() { return worker!=null || Arrays.stream(paid).anyMatch(n -> n>0); }
    boolean ready() { return required[3] > 0 && Arrays.equals(paid, required); }
    int index(Road road, int step) {
        return road.key().first().equals(origin) ? step : road.points().size() - 1 - step;
    }

    boolean apply(Road road, UUID from, Inventory inventory, int action) {
        if(action==4 && blocked && !road.open() && worker!=null && ready() && RoadConfig.PAID_CONSTRUCTION.get()
                && inventory.player.getUUID().equals(customer) && (road.key().first().equals(from)||road.key().second().equals(from))){
            blocked=false; failures=0; pause=""; audit=0; road.retryAt=0; road.stalledAttempts=0;
            return true;
        }
        if (!road.surveyed() || road.open() || worker != null || !RoadConfig.PAID_CONSTRUCTION.get()
                || !road.key().first().equals(from) && !road.key().second().equals(from)) return false;
        if (action == 4 && ready()) {
            customer = inventory.player.getUUID();
            origin = from;
            worker = UUID.randomUUID();
            position = Vec3.atBottomCenterOf(road.points().get(index(road, 0))).add(0, 3.5, 0);
            return true;
        }
        if (action < 0 || action >= paid.length) return false;
        int before = paid[action];
        for (var stack : inventory.items) {
            if (paid[action] >= required[action]) break;
            if (stack.isEmpty() || !accepts(action, stack)) continue;
            int amount = Math.min(stack.getCount(), required[action] - paid[action]);
            stack.shrink(amount);
            paid[action] += amount;
        }
        if (paid[action] == before) return false;
        inventory.setChanged();
        return true;
    }

    String status(Road road) {
        if (road.open()) return "Дорога открыта";
        if (road.unavailable()) return "Маршрут недоступен";
        if (road.paused) return "Разведка приостановлена";
        if (!road.surveyed()) return road.exploring() ? road.running ? "Разведка" : "В очереди" : "Не обследован";
        if (!RoadConfig.PAID_CONSTRUCTION.get()) return "Стройка отключена сервером";
        if (!pause.isEmpty()) return "Стройка приостановлена";
        if (worker != null) return checked==road.points().size()?"Проверка дороги":"Зодчий работает";
        return ready() ? "Готов к строительству" : committed() ? "Ожидает материалов" : "Маршрут рассчитан";
    }

    public record View(UUID id, int x, int z, int distance, int control, String detail, String name, int length, int[] cost, int[] deposits, String state, int percent,
                       boolean active, boolean ready) {
        public View from(String source){
            return new View(id,x,z,distance,control,source+"\n"+detail,name,length,cost,deposits,state,percent,active,ready);
        }
    }

    public static View view(Road road, String name) {
        return view(road, name, road.key().second(), BlockPos.ZERO,0,null);
    }

    public static View view(Road road,String name,UUID id,BlockPos pos,int distance,UUID viewer) {
        if (road==null) return new View(id,pos.getX(),pos.getZ(),distance,5,"",name,0,new int[4],new int[4],"Не обследован",0,true,false);
        var p = road.project;
        int n = road.points().size();
        boolean mine = road.unavailable() || road.surveyor==null || road.surveyor.equals(viewer);
        int control = road.surveyed() || !mine ? 0 : road.exploring() ? 6 : road.paused ? 8 : road.unavailable() ? 9 : 5;
        String detail = road.surveyed() ? p.pause : road.unavailable() ? road.planningStatus :
                road.explored()>0 ? "Изучено позиций " + road.explored() : road.exploring() ? "Выбор стоянок" : "";
        if(!road.surveyed() && (road.exploring()||road.paused) && !road.planningStatus.isEmpty())detail=road.planningStatus;
        if(road.plan!=null && p.pause.isEmpty()){
            detail=road.plan.summary();
            if(p.worker!=null && !road.open()){
                int i=p.index(road,Math.min(n-1,road.finished.cardinality()));
                var strip=road.plan.strips.get(i);
                int done=road.finished.cardinality();
                int built=done==0?0:Math.abs(road.plan.cumulative[p.index(road,done-1)]-road.plan.cumulative[p.index(road,0)]);
                detail=(p.checked==n?"Проверка "+p.audit+"/"+n:road.plan.kinds.get(i).label+" "+road.plan.number(i)+"/"+road.plan.starts.size())
                        +"\n"+(road.plan.cursor<strip.length?CivilPlan.action(strip[road.plan.cursor]).label:"Готово")+" · "+built+" бл. · ост. "+(road.plan.meters-built);
            }
        }
        return new View(id,pos.getX(),pos.getZ(),distance,control,detail,name, road.plan==null?Math.max(0,n-1):road.plan.meters, p.required.clone(), p.paid.clone(), p.status(road),
                road.open() ? 100 : Math.min(99, 100 * road.finished.cardinality() / Math.max(1, n)),
                road.open() || p.worker != null && (!p.blocked || !p.customer.equals(viewer)) || !road.surveyed() || !RoadConfig.PAID_CONSTRUCTION.get(), p.ready());
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putIntArray("Cost", required);
        tag.putIntArray("Paid", paid);
        if (worker != null) {
            tag.putUUID("Worker", worker);
            tag.putUUID("Customer", customer);
            tag.putUUID("Origin", origin);
            tag.putDouble("X", position.x);
            tag.putDouble("Y", position.y);
            tag.putDouble("Z", position.z);
            tag.putString("Pause", pause);
            tag.putInt("Checked", checked);
            tag.putInt("Audit", audit);
            tag.putInt("Failures",failures);
            tag.putInt("Detours", detours);
            tag.putBoolean("Blocked", blocked);
            tag.putBoolean("Notify", notifyCustomer);
        }
        return tag;
    }

    void load(CompoundTag tag) {
        if (tag.getIntArray("Cost").length != 4 || tag.getIntArray("Paid").length != 4) return;
        System.arraycopy(tag.getIntArray("Cost"), 0, required, 0, 4);
        System.arraycopy(tag.getIntArray("Paid"), 0, paid, 0, 4);
        if (tag.hasUUID("Worker")) {
            worker = tag.getUUID("Worker");
            customer = tag.getUUID("Customer");
            origin = tag.getUUID("Origin");
            position = new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
            pause = tag.getString("Pause");
            checked = tag.getInt("Checked");
            audit = tag.getInt("Audit");
            failures=tag.getInt("Failures");
            detours = tag.getInt("Detours");
            blocked = tag.getBoolean("Blocked");
            notifyCustomer = tag.getBoolean("Notify");
        }
    }
}
