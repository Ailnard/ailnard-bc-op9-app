// Schnittstelle der BRouter-App (https://github.com/abrensch/brouter, MIT-Lizenz).
// Unverändert übernommen bis auf die Kommentare; Paket und Name müssen gleich bleiben.
// Parameter und Rückgabe siehe core/BRouter.kt.
package btools.routingapp;

interface IBRouterService {
    String getTrackFromParams(in Bundle params);
}
