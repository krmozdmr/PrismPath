package com.prismpath.html;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.backends.gwt.GwtApplication;
import com.badlogic.gdx.backends.gwt.GwtApplicationConfiguration;
import com.prismpath.PrismPathGame;

/**
 * Browser-Starter. Das Spiel füllt das Fenster und skaliert wie auf dem
 * Desktop über seine Viewports. Online spielt es mit dem Server, von dem die
 * Seite geladen wurde.
 */
public class HtmlLauncher extends GwtApplication {

    @Override
    public GwtApplicationConfiguration getConfig() {
        GwtApplicationConfiguration config = new GwtApplicationConfiguration(true);
        config.padHorizontal = 0;
        config.padVertical = 0;
        return config;
    }

    @Override
    public ApplicationListener createApplicationListener() {
        return new PrismPathGame(GwtNetClient::new, GwtNetClient.sameOriginUrl());
    }
}
