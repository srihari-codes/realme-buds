import React, { useCallback, useState } from 'react';
import { useBuds } from './hooks/useBuds';
import { accentForMode } from './components/accent';
import { BottomSheet, SheetConfig } from './components/BottomSheet';
import { ControlsTab } from './components/ControlsTab';
import { DevicesTab } from './components/DevicesTab';
import { HomeTab } from './components/HomeTab';
import { SegmentedBar } from './components/SegmentedBar';
import { SoundTab } from './components/SoundTab';
import { ToastContainer, ToastMessage } from './components/Toast';

const TAB_LABELS = ['Home', 'Sound', 'Controls', 'Devices'] as const;

export function App() {
  const buds = useBuds();
  const [activeTab, setActiveTab] = useState(0);
  const [sheet, setSheet] = useState<SheetConfig | null>(null);
  const [toasts, setToasts] = useState<ToastMessage[]>([]);

  const accent = accentForMode(buds.ancMode);

  const addToast = useCallback((type: ToastMessage['type'], title: string, message?: string) => {
    const id = Math.random().toString(36).slice(2, 9);
    setToasts((prev) => [...prev, { id, type, title, message }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 3200);
  }, []);

  const dismissToast = useCallback((id: string) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const handleConnectTap = async () => {
    if (buds.connectionState === 'connected' || buds.connectionState === 'connecting' || buds.connectionState === 'reconnecting') {
      await buds.disconnect();
      return;
    }
    try {
      await buds.connect(false);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : String(err);
      addToast('error', 'Could not connect', msg);
    }
  };

  const handlePickDevice = async () => {
    try {
      if (buds.connectionState === 'connected') {
        await buds.disconnect();
      }
      await buds.connect(true);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : String(err);
      addToast('error', 'Could not connect', msg);
    }
  };

  const handleAncSelected = async (modeByte: number) => {
    const res = await buds.setAncMode(modeByte);
    if (!res.ok && res.message) {
      addToast('info', res.message);
    }
  };

  const handleSwitchToggle = async (id: number, on: boolean) => {
    const res = await buds.setFeatureSwitch(id, on);
    if (!res.ok && res.message) {
      addToast('info', res.message);
    } else if (res.message) {
      addToast('info', res.message);
    }
  };

  const handleVolumeEnhToggle = async (on: boolean) => {
    const ok = await buds.setVolumeEnhancer(on);
    if (!ok && buds.connectionState !== 'connected') {
      addToast('info', 'Connect earbuds first');
    }
  };

  const handleRefresh = async () => {
    await buds.refreshAll();
  };

  return (
    <div className="min-h-dvh w-full bg-[#08090B] text-[#F2F4F8] flex flex-col items-center">
      {/* Main centered studio column */}
      <main className="w-full max-w-[440px] flex-1 px-4 safe-top-pad pb-32">
        <div key={activeTab} className="animate-tab-in">
          {activeTab === 0 && (
            <HomeTab
              state={buds}
              onConnectTap={handleConnectTap}
              onRefreshTap={handleRefresh}
              onAncSelected={handleAncSelected}
              onSwitchToggle={handleSwitchToggle}
              onVolumeEnhToggle={handleVolumeEnhToggle}
              onOpenUsage={() => setActiveTab(3)}
            />
          )}
          {activeTab === 1 && (
            <SoundTab
              state={buds}
              onSelectBuiltInEq={(id) => void buds.setBuiltInEq(id)}
              onSaveCustomEq={(preset, isNew) => void buds.saveCustomEq(preset, isNew)}
              onDeleteCustomEq={(preset) => void buds.deleteCustomEq(preset)}
              onSwitchToggle={handleSwitchToggle}
              onDynamicBandChange={(band, level) => void buds.setDynamicBand(band, level)}
              onOpenSheet={setSheet}
            />
          )}
          {activeTab === 2 && (
            <ControlsTab
              state={buds}
              onSetGesture={(side, act, fn) => void buds.setGesture(side, act, fn)}
              onSetCycleMask={(mask) => void buds.setAncCycleMask(mask)}
              onOpenSheet={setSheet}
            />
          )}
          {activeTab === 3 && (
            <DevicesTab
              state={buds}
              onSwitchToggle={handleSwitchToggle}
              onDeviceConnectToggle={(dev, c) => void buds.setMultipointDeviceConnected(dev, c)}
              onFindBuds={(ring) => void buds.setFindBuds(ring)}
              onResetUsage={buds.resetLocalUsage}
              onPickDevice={handlePickDevice}
              onOpenSheet={setSheet}
            />
          )}
        </div>
      </main>

      {/* Bottom fade scrim */}
      <div
        className="fixed bottom-0 left-0 right-0 h-24 pointer-events-none z-20"
        style={{
          background:
            'linear-gradient(to bottom, rgba(8,9,11,0) 0%, rgba(8,9,11,0.85) 55%, rgba(8,9,11,1) 100%)',
        }}
      />

      {/* Single-border matte studio bottom navigation dock */}
      <nav
        aria-label="Primary navigation"
        className="fixed bottom-0 left-0 right-0 z-30 flex justify-center px-4 safe-bottom-dock pointer-events-none"
      >
        <div className="w-full max-w-[408px] pointer-events-auto rounded-2xl bg-[#111317]/95 border border-[#22262E]">
          <SegmentedBar
            labels={TAB_LABELS}
            selectedIndex={activeTab}
            accent={accent}
            compact
            showTrack={false}
            onSelect={setActiveTab}
          />
        </div>
      </nav>

      <BottomSheet sheet={sheet} onClose={() => setSheet(null)} />
      <ToastContainer toasts={toasts} onDismiss={dismissToast} />
    </div>
  );
}

export default App;
