package com.davidpe.overdriverally.infrastructure.gdx.screen;

/** Receives transition requests from screens; implemented by the composition root. */
@FunctionalInterface
public interface ScreenTransitionHandler {

  void onTransitionRequested(ScreenTransitionRequest request);
}
