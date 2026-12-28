package com.amusicas.vlcsync;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class PushToPcTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile t = getQsTile();
        if (t != null) {
            t.setState(Tile.STATE_ACTIVE);
            t.updateTile();
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        LanNode.ensureStarted(this);
        LanNode.pushToPcAsync(this, null);
    }
}
