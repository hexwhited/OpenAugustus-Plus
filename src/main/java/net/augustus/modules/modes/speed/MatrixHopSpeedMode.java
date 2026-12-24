package net.augustus.modules.modes.speed;

import net.augustus.events.EventMotion;
import net.augustus.events.EventMove;
import net.augustus.events.EventMoveEntity;
import net.augustus.events.EventMoveInput;
import net.augustus.modules.movement.Speed;
import net.augustus.utils.MoveUtil;
import net.augustus.utils.world.BlockUtil;

public class MatrixHopSpeedMode extends SpeedMode {
   private static final double NORMAL_JUMP_MOTION = 0.42;
   private static final double LOW_HOP_OFFSET = 3.48E-3;
   private static final float LOW_HOP_JUMP_FACTOR = 0.026F;
   private static final float DEFAULT_JUMP_FACTOR = 0.02F;
   private static final float LOW_HOP_SPEED_IN_AIR = 0.02035F;
   private static final float DEFAULT_SPEED_IN_AIR = 0.02F;
   private static final double AIR_STRAFE_THRESHOLD = 0.19;
   private static final float FALL_DISTANCE_THRESHOLD = 0.4F;

   public MatrixHopSpeedMode(String str, Speed speed) {
      super(str, speed);
   }

   @Override
   public void onEnable() {
      if (mc.thePlayer != null) {
         mc.thePlayer.jumpMovementFactor = DEFAULT_JUMP_FACTOR;
      }
   }

   @Override
   public void onDisable() {
      if (mc.thePlayer != null) {
         mc.thePlayer.jumpMovementFactor = DEFAULT_JUMP_FACTOR;
         mc.thePlayer.setSpeedInAir(DEFAULT_SPEED_IN_AIR);
      }
   }

   @Override
   public void onPreUpdate() {
      if (mc.thePlayer == null) {
         return;
      }

      if (mc.thePlayer.isInWater() || mc.thePlayer.isInLava() || mc.thePlayer.isInWeb() || mc.thePlayer.isOnLadder()) {
         return;
      }

      boolean lowHop = this.speed.matrixLowHop.getValue();
      if (lowHop) {
         mc.thePlayer.jumpMovementFactor = LOW_HOP_JUMP_FACTOR;
      }

      if (!MoveUtil.isMoving()) {
         return;
      }

      boolean scaffoldActive = BlockUtil.isScaffoldActiveAndValid();
      double horizontalSpeed = MoveUtil.getSpeed();

      if (mc.thePlayer.onGround) {
         double targetSpeed = scaffoldActive
            ? horizontalSpeed
            : horizontalSpeed + this.speed.extraGroundBoost.getValue();
         MoveUtil.strafe(targetSpeed, 1.0F);
         mc.thePlayer.motionY = this.getHopMotion();
         mc.thePlayer.isAirBorne = true;
      } else if (!scaffoldActive && horizontalSpeed < AIR_STRAFE_THRESHOLD) {
         MoveUtil.strafe();
      }

      if (mc.thePlayer.fallDistance <= FALL_DISTANCE_THRESHOLD && mc.thePlayer.moveStrafing == 0.0F) {
         mc.thePlayer.setSpeedInAir(LOW_HOP_SPEED_IN_AIR);
      } else {
         mc.thePlayer.setSpeedInAir(DEFAULT_SPEED_IN_AIR);
      }
   }

   @Override
   public void onPostUpdate() {
   }

   @Override
   public void onMotion(EventMotion event) {
   }

   @Override
   public void onMoveEntity(EventMoveEntity event) {
   }

   @Override
   public void onPreMoveInput(EventMoveInput event) {
   }

   @Override
   public void onJumpMove(EventMove event) {
      // Neutralise the vanilla sprint-jump boost for a manual space jump so it cannot
      // stack extra horizontal motion on top of the Matrix hop. Jumps issued by other
      // modules (Step, Scaffold, LongJump, ...) are left untouched.
      if (mc.thePlayer == null || !mc.thePlayer.jumping) {
         return;
      }

      event.cancel();
      if (mc.thePlayer.onGround) {
         mc.thePlayer.motionY = this.getHopMotion();
         mc.thePlayer.isAirBorne = true;
      }
   }

   private double getHopMotion() {
      return this.speed.matrixLowHop.getValue() ? NORMAL_JUMP_MOTION - LOW_HOP_OFFSET : NORMAL_JUMP_MOTION;
   }
}