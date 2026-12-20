package com.foom.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Server-side movement and interruptions for one participant. */
final class CaterpillarDance extends Goal {
    private static final Vec3 SUPPORT_PROBE = new Vec3(0,-0.65,0);
    private static final double EPS = 0.0001;
    private final Caterpillar foom;
    private BlockPos music;
    private long retryAt;
    private Vec3 center;
    private Vec3 danceFloor;
    private Vec3 rear;
    private DanceKind current = DanceKind.NONE;
    private CaterpillarDance predecessor;
    private long congaEnds;
    private boolean landingFromDance;
    private boolean ending;

    CaterpillarDance(Caterpillar foom) {
        this.foom = foom;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    boolean hear(BlockPos source) {
        if (ending || (music != null && !music.equals(source)) || !eligible()
                || foom.level().getGameTime() < retryAt) return false;
        music = source;
        return true;
    }

    void silence(BlockPos source) {
        if (!source.equals(music) || ending) return;
        var pose = foom.dancePose();
        if (eligible() && pose.articulated() && pose.amount(foom,0) > 0 && withinMusic(foom.position())) {
            ending = true;
            int end = Math.min(pose.duration(),(int)pose.age(foom,0)+20);
            foom.setDancePose(new CaterpillarDancePose(pose.kind(), pose.start(), end, pose.leadIn(),
                    pose.speed(), pose.phase(), pose.yaw()));
        } else {
            music = null;
            finish();
        }
    }

    boolean finishingAt(BlockPos source) {
        return ending && source.equals(music);
    }

    boolean attending(BlockPos source) {
        return source.equals(music) && !ending && current != DanceKind.NONE && eligible()
                && withinMusic(foom.position());
    }

    private boolean eligible() {
        return foom.isAlive() && !foom.isNoAi() && !foom.isVehicle() && !foom.isPassenger()
                && !foom.isInLiquid() && foom.hurtTime == 0 && !foom.inDanceCombat();
    }

    @Override public boolean canUse() {
        return withinMusic(foom.position()) && eligible() && foom.level().getGameTime() >= retryAt && grounded();
    }

    @Override public boolean canContinueToUse() {
        return current != DanceKind.NONE && eligible() && withinMusic(foom.position());
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        foom.habits().interrupt(false);
        foom.setPettingStarted(-1L);
        if (current == DanceKind.NONE) choose(DanceKind.NONE);
    }

    @Override public void stop() { finish(); }

    void interrupt() {
        retryAt = foom.level().getGameTime()+50;
        finish();
    }

    private void finish() {
        if (ending) music = null;
        ending = false;
        if (current == DanceKind.NONE) return;
        if (current == DanceKind.DISCO || current == DanceKind.THE_WORM) landingFromDance = !foom.onGround();
        current = DanceKind.NONE;
        predecessor = null;
        foom.setDancePose(CaterpillarDancePose.NONE);
        foom.getNavigation().stop();
    }

    boolean consumesDanceFall() {
        return landingFromDance;
    }

    void afterTick() {
        if (foom.onGround()) landingFromDance = false;
    }

    @Override public void tick() {
        if (!canContinueToUse()) { finish(); return; }
        var pose = foom.dancePose();
        if (pose.age(foom,0) < pose.leadIn()) {
            Vec3 sound = Vec3.atCenterOf(music);
            foom.getLookControl().setLookAt(sound.x,sound.y,sound.z,35,20);
        }
        if (pose.age(foom,0) >= pose.duration()) {
            if (ending || current == DanceKind.CONGA) finish();
            else choose(current);
        }
    }

    private void choose(DanceKind previous) {
        ArrayList<DanceKind> options = new ArrayList<>();
        for (DanceKind kind : new DanceKind[]{DanceKind.FIGURE_EIGHT,DanceKind.DISCO,DanceKind.THE_WORM}) {
            if (kind != previous) options.add(kind);
        }
        if (previous != DanceKind.NONE) options.add(previous);
        while (!options.isEmpty()) {
            int index = options.size() == 1 ? 0 : foom.getRandom().nextInt(options.size()-(previous == DanceKind.NONE ? 0 : 1));
            if (begin(options.remove(index),null,0)) return;
        }
        interrupt();
    }

    boolean begin(DanceKind kind, CaterpillarDance preceding, long trainEnd) {
        if (!eligible() || !grounded() || !withinMusic(foom.position())) return false;
        long now = foom.level().getGameTime();
        float speed = 0.88F + foom.getRandom().nextFloat()*0.24F;
        float phase = foom.getRandom().nextFloat()*Mth.TWO_PI;
        float yaw = foom.yBodyRot;
        int duration = kind == DanceKind.CONGA ? (int)(trainEnd-now) : 160 + foom.getRandom().nextInt(81);
        int leadIn = current == DanceKind.NONE && kind != DanceKind.CONGA ? CaterpillarDancePose.LISTEN_TICKS : 0;
        var pose = new CaterpillarDancePose(kind, now, duration, leadIn, speed, phase, yaw);
        Vec3 start = foom.position();
        Vec3 floor = start;
        Vec3 rearAnchor = start.add(CaterpillarTrail.behind(yaw,foom.segmentSpacing(foom.getSegmentCount()-1)));
        if (kind == DanceKind.FIGURE_EIGHT) {
            // The first loop may cross the jukebox or leave hearing range. Try the
            // other quadrants while keeping the same starting position and yaw.
            boolean fits = false;
            for (int quadrant = 0; quadrant < 4 && !fits; quadrant++) {
                float candidate = phase + quadrant * Mth.HALF_PI;
                floor = start.subtract(eight(candidate,yaw));
                fits = true;
                for (int i = 0; i < 12; i++) {
                    Vec3 point = floor.add(eight(i*Mth.TWO_PI/12, yaw));
                    if (!withinMusic(point) || !safeGround(point)) {
                        fits = false;
                        break;
                    }
                }
                if (fits) pose = new CaterpillarDancePose(kind, now, duration, leadIn, speed, candidate, yaw);
            }
            if (!fits) return false;
        } else if (kind == DanceKind.DISCO || kind == DanceKind.THE_WORM) {
            if (kind == DanceKind.DISCO && !safeGround(rearAnchor)) return false;
            // Sample the full rise as well as the upright peak before reserving this spot.
            for (int step : new int[]{0,10,20,29,37}) {
                var probe = new CaterpillarDancePose(kind, now - leadIn - step, duration, leadIn, speed, phase, yaw);
                var joints = probe.joints(foom,0);
                Vec3 head = kind == DanceKind.DISCO ? rearAnchor.subtract(joints[joints.length-1])
                        : start.add(0,probe.headLift(foom,0),0);
                if (!clearPose(head,joints)) return false;
                if (!safeGround(new Vec3(head.x,start.y,head.z))) return false;
                if (step == 0) {
                    for (Vec3 joint : joints) {
                        if (!supported(headBox(head.add(joint)))) return false;
                    }
                }
            }
        } else if (!safeGround(start)) return false;
        center = start;
        danceFloor = floor;
        rear = rearAnchor;
        predecessor = preceding;
        congaEnds = trainEnd;
        current = kind;
        foom.getNavigation().stop();
        foom.setDeltaMovement(Vec3.ZERO);
        foom.setDancePose(pose);
        return true;
    }

    boolean travel() {
        if (current == DanceKind.NONE) return false;
        if (!canContinueToUse()) { finish(); return false; }
        var pose = foom.dancePose();
        float age = pose.age(foom,0);
        if (age < pose.leadIn()) {
            foom.move(MoverType.SELF,new Vec3(0,-0.05,0));
            foom.setDeltaMovement(Vec3.ZERO);
            return true;
        }
        return switch (current) {
            case FIGURE_EIGHT -> figure(pose,age);
            case DISCO, THE_WORM -> articulated(pose,age);
            case CONGA -> conga(pose,age);
            case NONE -> false;
        };
    }

    private boolean figure(CaterpillarDancePose pose, float age) {
        float time = pose.beat(age,120);
        Vec3 next = danceFloor.add(eight(time+0.052F*pose.speed(),pose.yaw()));
        Vec3 tangent = eight(time+0.07F,pose.yaw()).subtract(eight(time-0.07F,pose.yaw()));
        boolean hop = foom.onGround() && ((int) (age - pose.leadIn())) % 42 == 22
                && clear(headBox(foom.position()).expandTowards(0,0.55,0));
        return stride(next,tangent,0.18,hop);
    }

    private boolean articulated(CaterpillarDancePose pose, float age) {
        Vec3[] joints = pose.joints(foom,0);
        Vec3 head;
        float yaw = pose.yaw();
        if (current == DanceKind.DISCO) {
            head = rear.subtract(joints[joints.length-1]);
            yaw += pose.amount(foom,0)*12*Mth.sin(pose.beat(age,42));
        } else {
            Vec3 flat = foom.position().add(Vec3.directionFromRotation(0,yaw).scale(0.026 * pose.amount(foom,0)));
            flat = new Vec3(flat.x,center.y,flat.z);
            if (flat.distanceToSqr(center) > 3.7*3.7 || !safeGround(flat) || !withinMusic(flat)) {
                flat = new Vec3(foom.getX(),center.y,foom.getZ());
            }
            head = flat.add(0,pose.headLift(foom,0),0);
        }
        if (!clearPose(head,joints) || !safeGround(new Vec3(head.x,center.y,head.z))) return redirect();
        Vec3 delta = head.subtract(foom.position());
        if (!moveSafely(delta, true)) return redirect();
        if (pose.amount(foom,0) < 0.005F && Math.abs(foom.getY()-center.y) < 0.002) {
            foom.move(MoverType.SELF,new Vec3(0,-0.035,0));
        }
        orient(yaw);
        foom.fallDistance = 0;
        return true;
    }

    private boolean conga(CaterpillarDancePose pose, float age) {
        if (foom.level().getGameTime() >= congaEnds) { finish(); return false; }
        if (predecessor != null) {
            if (!predecessor.attending(music) || predecessor.current != DanceKind.CONGA) { finish(); return false; }
            Caterpillar leader = predecessor.foom;
            Vec3 tail = leader.getSegmentPosition(leader.getSegmentCount()-1,1);
            Vec3 previous = leader.getSegmentCount() == 1 ? leader.position()
                    : leader.getSegmentPosition(leader.getSegmentCount()-2,1);
            Vec3 back = tail.subtract(previous).multiply(1,0,1).normalize();
            Vec3 next = tail.add(back.scale((leader.getBbWidth()+foom.getBbWidth())*0.5+0.32));
            Vec3 towards = next.subtract(foom.position());
            double speed = towards.horizontalDistanceSqr() > 2.5 * 2.5 ? 0.20 : 0.12;
            return stride(next, towards, speed, false);
        }
        float t = pose.beat(age,144)-pose.phase();
        Vec3 step = Vec3.directionFromRotation(0,pose.yaw()).scale(2.1*Mth.sin(t))
                .add(Vec3.directionFromRotation(0,pose.yaw()-90).scale(2.1*(1-Mth.cos(t))));
        Vec3 next = center.add(step);
        return stride(next,next.subtract(foom.position()),0.108,false);
    }

    boolean canLead(BlockPos source) {
        if (!attending(source) || !grounded()) return false;
        for (int i = 0; i < 12; i++) {
            float t = i*Mth.TWO_PI/12;
            Vec3 step = Vec3.directionFromRotation(0,foom.yBodyRot).scale(2.1*Mth.sin(t))
                    .add(Vec3.directionFromRotation(0,foom.yBodyRot-90).scale(2.1*(1-Mth.cos(t))));
            Vec3 target = foom.position().add(step);
            if (!withinMusic(target) || !safeGround(target)) return false;
        }
        return true;
    }

    boolean canFollow(CaterpillarDance preceding) {
        return canFollow(preceding, foom.distanceToSqr(preceding.foom));
    }

    boolean canFollow(CaterpillarDance preceding, double distanceSquared) {
        if (!grounded() || distanceSquared > 11*11) return false;
        var guide = preceding.foom;
        double gap = (foom.getBbWidth() + guide.getBbWidth()) * 0.5 + 0.32;
        double length = guide.segmentSpacing(guide.getSegmentCount() - 1);
        var next = guide.position().add(CaterpillarTrail.behind(guide.yBodyRot, length + gap));
        var move = next.subtract(foom.position()).multiply(1,0,1);
        if (move.lengthSqr() > 11 * 11) return false;
        int samples = Math.max(1,(int)Math.ceil(move.length()));
        for (int i = 1; i <= samples; i++) {
            Vec3 target = foom.position().add(move.scale((double)i/samples));
            if (!withinMusic(target) || !safeGround(target)) return false;
        }
        return true;
    }

    private boolean stride(Vec3 target, Vec3 tangent, double speed, boolean hop) {
        Vec3 flat = target.subtract(foom.position()).multiply(1,0,1);
        if (flat.lengthSqr() > speed*speed) flat = flat.normalize().scale(speed);
        Vec3 ground = new Vec3(foom.getX()+flat.x,center.y,foom.getZ()+flat.z);
        if (!withinMusic(ground) || !safeGround(ground)) return redirect();
        double vertical = hop ? 0.24 : foom.onGround() ? -0.045 : (foom.getDeltaMovement().y-0.08)*0.98;
        Vec3 delta = flat.add(0,vertical,0);
        if (!moveSafely(delta,false)) return redirect();
        foom.setDeltaMovement(0,foom.verticalCollision ? 0 : vertical,0);
        if (tangent.horizontalDistanceSqr() > EPS) orient((float)-Mth.atan2(tangent.x,tangent.z)*Mth.RAD_TO_DEG);
        return true;
    }

    private boolean redirect() {
        // Wait for gravity to settle a lifted head before attempting another pattern.
        if (foom.onGround() && current != DanceKind.CONGA) choose(current);
        else interrupt();
        return current != DanceKind.NONE;
    }

    private boolean moveSafely(Vec3 delta, boolean pose) {
        AABB box = foom.getBoundingBox();
        if (!loaded(box.expandTowards(delta))) return false;
        Vec3 allowed = Entity.collideBoundingBox(foom,delta,box,foom.level(),java.util.List.of());
        if (allowed.subtract(delta).horizontalDistanceSqr() > EPS
                || pose && Math.abs(allowed.y-delta.y) > EPS) return false;
        foom.move(MoverType.SELF,delta);
        foom.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    private static Vec3 eight(float time, float yaw) {
        return Vec3.directionFromRotation(0,yaw-90).scale(2*Mth.sin(time))
                .add(Vec3.directionFromRotation(0,yaw).scale(Mth.sin(2*time)));
    }

    private boolean withinMusic(Vec3 point) {
        return music != null && Vec3.atCenterOf(music).distanceToSqr(point) <= CaterpillarDanceParties.HEARING_RADIUS_SQUARED;
    }

    boolean grounded() {
        if (foom.onGround()) return true;
        // A stationary mob can have a clear onGround flag between movement updates.
        var box = foom.getBoundingBox();
        var down = new Vec3(0, -0.06, 0);
        return Math.abs(foom.getDeltaMovement().y) < 0.1 && loaded(box.expandTowards(down))
                && Entity.collideBoundingBox(foom, down, box, foom.level(), java.util.List.of()).y > -0.05;
    }

    private AABB headBox(Vec3 at) { return foom.getBoundingBox().move(at.subtract(foom.position())); }

    private boolean safeGround(Vec3 point) {
        AABB box = headBox(point);
        return clear(box) && supported(box);
    }

    private boolean supported(AABB box) {
        return loaded(box.expandTowards(SUPPORT_PROBE))
                && Entity.collideBoundingBox(foom,SUPPORT_PROBE,box,foom.level(),java.util.List.of()).y > SUPPORT_PROBE.y + EPS;
    }

    private boolean clearPose(Vec3 head, Vec3[] joints) {
        if (!withinMusic(head) || !clear(headBox(head))) return false;
        for (int i = 0; i < joints.length; i++) {
            AABB bounds = foom.segmentBounds(i);
            Vec3 origin = new Vec3(bounds.getCenter().x,bounds.minY,bounds.getCenter().z);
            Vec3 wanted = head.add(joints[i]);
            AABB target = bounds.move(wanted.subtract(origin));
            if (!clear(target.minmax(bounds))) return false;
        }
        return true;
    }

    private boolean clear(AABB box) {
        return loaded(box) && !foom.level().getBlockCollisions(foom,box.deflate(0.002)).iterator().hasNext();
    }

    private boolean loaded(AABB box) {
        return foom.level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ));
    }

    private void orient(float yaw) {
        foom.setYRot(yaw);
        foom.setYHeadRot(yaw);
        foom.yBodyRot = yaw;
    }

    Caterpillar foom() { return foom; }
    boolean inConga() { return current == DanceKind.CONGA; }
    void leaveConga() { if (inConga()) finish(); }
}
