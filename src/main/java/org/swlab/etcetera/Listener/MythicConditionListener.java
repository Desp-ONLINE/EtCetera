package org.swlab.etcetera.Listener;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.conditions.IEntityComparisonCondition;
import io.lumine.mythic.bukkit.events.MythicConditionLoadEvent;
import io.lumine.mythic.core.skills.SkillCondition;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.util.Vector;

/**
 * MythicMobs 스킬에서 쓰는 조건을 등록한다.
 * facingcaster{a=70}: 플레이어가 보스 쪽을 바라보고 있으면 참이다. (야누스 달의 시선)
 */
public class MythicConditionListener implements Listener {

    @EventHandler
    public void onConditionLoad(MythicConditionLoadEvent event) {
        if (event.getConditionName().equalsIgnoreCase("facingcaster")) {
            event.register(new FacingCasterCondition(event.getConfig()));
        }
    }

    private static class FacingCasterCondition extends SkillCondition implements IEntityComparisonCondition {

        private final double angle;

        private FacingCasterCondition(MythicLineConfig config) {
            super(config.getLine());
            this.angle = config.getDouble(new String[]{"angle", "a"}, 70);
        }

        @Override
        public boolean check(AbstractEntity first, AbstractEntity second) {
            Entity a = first.getBukkitEntity();
            Entity b = second.getBukkitEntity();
            Player viewer = a instanceof Player player ? player : b instanceof Player player ? player : null;
            if (viewer == null) {
                return false;
            }
            Entity subject = viewer == a ? b : a;
            Vector look = viewer.getEyeLocation().getDirection().setY(0);
            Vector toSubject = subject.getLocation().toVector().subtract(viewer.getLocation().toVector()).setY(0);
            if (look.lengthSquared() < 1.0E-6 || toSubject.lengthSquared() < 1.0E-6) {
                return false;
            }
            return Math.toDegrees(look.angle(toSubject)) <= angle;
        }
    }
}
