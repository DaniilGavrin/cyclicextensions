package ru.bytewizard.cyclicextensions.pipes;

/** Optional harvest signal. Only the single pipe directly underneath subscribes. */
public interface PotSource {
    void cyclicextensions$watch(PipeRouter router);
    void cyclicextensions$wake();
}
