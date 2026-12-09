package com.stockpulse.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SignalDetectorTest {

    @Test
    void spikeIsVelocityAboveMultipleOfPeerAverage() {
        // PRD-008 seed: apparel peers average 7, so the spike threshold is 21
        assertThat(SignalDetector.isSpike(21, 7.0, 3.0)).isFalse();
        assertThat(SignalDetector.isSpike(22, 7.0, 3.0)).isTrue();
    }

    @Test
    void noPeersMeansNoSpikeAndIdlePeersUseAFloor() {
        assertThat(SignalDetector.isSpike(100, null, 3.0)).isFalse();
        assertThat(SignalDetector.isSpike(2, 0.0, 3.0)).isFalse();
        assertThat(SignalDetector.isSpike(4, 0.0, 3.0)).isTrue();
    }
}
