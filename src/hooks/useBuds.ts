import { useState, useEffect, useCallback } from 'react';
import { budsConnection, BudsState } from '../bluetooth/connection';
import { CustomEqPreset, MultipointDevice } from '../protocol/types';

export function useBuds() {
  const [state, setState] = useState<BudsState>(() => budsConnection.getState());

  useEffect(() => {
    return budsConnection.subscribe(setState);
  }, []);

  const connect = useCallback(async (preferChooser: boolean = false) => {
    return budsConnection.connect('auto', preferChooser);
  }, []);

  const disconnect = useCallback(async () => {
    return budsConnection.disconnect();
  }, []);

  const refreshAll = useCallback(async () => {
    return budsConnection.refreshAll();
  }, []);

  const setAncMode = useCallback(async (modeByte: number) => {
    return budsConnection.setAncMode(modeByte);
  }, []);

  const setAncCycleMask = useCallback(async (mask: number) => {
    return budsConnection.setAncCycleMask(mask);
  }, []);

  const setBuiltInEq = useCallback(async (id: number) => {
    return budsConnection.setBuiltInEq(id);
  }, []);

  const saveCustomEq = useCallback(async (preset: CustomEqPreset, createNew: boolean = false) => {
    return budsConnection.saveCustomEq(preset, createNew);
  }, []);

  const deleteCustomEq = useCallback(async (preset: CustomEqPreset) => {
    return budsConnection.deleteCustomEq(preset);
  }, []);

  const setDynamicBand = useCallback(async (band: number, level: number) => {
    return budsConnection.setDynamicBand(band, level);
  }, []);

  const setVolumeEnhancer = useCallback(async (on: boolean) => {
    return budsConnection.setVolumeEnhancer(on);
  }, []);

  const setFeatureSwitch = useCallback(async (id: number, on: boolean) => {
    return budsConnection.setFeatureSwitch(id, on);
  }, []);

  const setGesture = useCallback(async (side: number, actionByte: number, fnCode: number) => {
    return budsConnection.setGesture(side, actionByte, fnCode);
  }, []);

  const setMultipointDeviceConnected = useCallback(
    async (device: MultipointDevice, connectDev: boolean) => {
      return budsConnection.setMultipointDeviceConnected(device, connectDev);
    },
    []
  );

  const setFindBuds = useCallback(async (ring: boolean) => {
    return budsConnection.setFindBuds(ring);
  }, []);

  const resetLocalUsage = useCallback(() => {
    budsConnection.resetLocalUsage();
  }, []);

  return {
    ...state,
    connect,
    disconnect,
    refreshAll,
    setAncMode,
    setAncCycleMask,
    setBuiltInEq,
    saveCustomEq,
    deleteCustomEq,
    setDynamicBand,
    setVolumeEnhancer,
    setFeatureSwitch,
    setGesture,
    setMultipointDeviceConnected,
    setFindBuds,
    resetLocalUsage,
  };
}
