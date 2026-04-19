"""
TwinShield v3.0 — Python Flask CTI Engine
==========================================
Enhancements:
  ★ GeoVelocity  — Impossible Travel Detection
  ★ Isolation Forest — ML Anomaly Detection

Install: pip install flask requests scikit-learn numpy
Run:     python app.py
"""

from flask import Flask, request, jsonify
from datetime import datetime
import logging, math, requests, numpy as np
from sklearn.ensemble import IsolationForest
from collections import defaultdict

app = Flask(__name__)
logging.basicConfig(level=logging.DEBUG,
    format="%(asctime)s [TwinShield-CTI] %(levelname)s - %(message)s")
logger = logging.getLogger(__name__)

# ── In-memory stores (use Redis in production) ───────────────────
user_tx_history    = defaultdict(list)   # userId → [[amount,hour,dayOfWeek], ...]
user_last_location = {}                  # userId → {ip, lat, lon, ts}
ip_geo_cache       = {}                  # ip → {lat, lon, city, country}

# ── Thresholds ────────────────────────────────────────────────────
SPEED_IMPOSSIBLE = 1200   # km/h — faster than a commercial jet
SAFE_HOUR_START  = 6
SAFE_HOUR_END    = 22
HIGH_SCORE       = 5
MEDIUM_SCORE     = 2

# ════════════════════════════════════════════════════════════════
# HAVERSINE DISTANCE (km between two lat/lon points)
# ════════════════════════════════════════════════════════════════
def haversine(lat1, lon1, lat2, lon2):
    R = 6371
    dlat = math.radians(lat2 - lat1)
    dlon = math.radians(lon2 - lon1)
    a = (math.sin(dlat/2)**2 +
         math.cos(math.radians(lat1)) *
         math.cos(math.radians(lat2)) *
         math.sin(dlon/2)**2)
    return R * 2 * math.asin(math.sqrt(a))

# ════════════════════════════════════════════════════════════════
# GEOIP LOOKUP via ip-api.com (free, no key needed)
# ════════════════════════════════════════════════════════════════
def get_geo(ip):
    if not ip or ip in ("127.0.0.1", "0:0:0:0:0:0:0:1", "SMS-ORIGIN"):
        return None
    if ip in ip_geo_cache:
        return ip_geo_cache[ip]
    try:
        r = requests.get(
            f"http://ip-api.com/json/{ip}?fields=status,lat,lon,city,country",
            timeout=3
        )
        data = r.json()
        if data.get("status") == "success":
            geo = {"lat": data["lat"], "lon": data["lon"],
                   "city": data.get("city","?"), "country": data.get("country","?")}
            ip_geo_cache[ip] = geo
            return geo
    except Exception as e:
        logger.warning(f"GeoIP lookup failed for {ip}: {e}")
    return None

# ════════════════════════════════════════════════════════════════
# GEOVELOCITY CHECK
# ════════════════════════════════════════════════════════════════
def check_geovelocity(user_id, ip, score, reasons):
    geo = get_geo(ip)
    if not geo:
        return score, reasons

    now_ts  = datetime.now().timestamp()
    last    = user_last_location.get(str(user_id))

    if last and last["ip"] != ip:
        dist_km    = haversine(last["lat"], last["lon"], geo["lat"], geo["lon"])
        elapsed_hr = max((now_ts - last["ts"]) / 3600, 1/3600)
        speed_kmh  = dist_km / elapsed_hr

        logger.info(
            f"[GeoVelocity] userId={user_id} | "
            f"{last['city']} → {geo['city']} | "
            f"{dist_km:.0f} km in {elapsed_hr*60:.1f} min | "
            f"{speed_kmh:.0f} km/h"
        )

        if speed_kmh > SPEED_IMPOSSIBLE:
            score += 5
            reasons.append(
                f"🌍 IMPOSSIBLE TRAVEL: {dist_km:.0f}km from {last['city']} "
                f"({last['country']}) to {geo['city']} ({geo['country']}) "
                f"in {elapsed_hr*60:.1f} min "
                f"(required speed: {speed_kmh:.0f} km/h — physically impossible)"
            )
        elif speed_kmh > 950:  # faster than a commercial plane
            score += 3
            reasons.append(
                f"🌍 Suspicious travel: {dist_km:.0f}km in {elapsed_hr*60:.1f} min "
                f"({geo['city']}, {geo['country']}) — faster than a plane"
            )
        elif dist_km > 500:
            score += 2
            reasons.append(
                f"🌍 Unusual location change: {dist_km:.0f}km from last location "
                f"({last['city']} → {geo['city']})"
            )

    # Update last known location
    user_last_location[str(user_id)] = {
        "ip": ip, "lat": geo["lat"], "lon": geo["lon"],
        "city": geo["city"], "country": geo["country"], "ts": now_ts
    }
    return score, reasons

# ════════════════════════════════════════════════════════════════
# ISOLATION FOREST — ML ANOMALY DETECTION
# Trained on this user's own transaction history.
# Detects complex multi-dimensional anomalies.
# ════════════════════════════════════════════════════════════════
def check_isolation_forest(user_id, amount, hour, day_of_week,
                            avg_amount, score, reasons):
    history = user_tx_history[str(user_id)]

    # Add current transaction to history
    history.append([amount, hour, day_of_week])

    # Need at least 10 data points to train meaningfully
    if len(history) < 10:
        logger.debug(
            f"[IsolationForest] userId={user_id} | "
            f"only {len(history)} samples — skipping (need 10+)"
        )
        return score, reasons

    try:
        X = np.array(history)

        # contamination = expected fraction of anomalies
        # 0.1 = expect ~10% of transactions to be anomalous
        clf = IsolationForest(
            n_estimators=100,
            contamination=0.1,
            random_state=42
        )
        clf.fit(X)

        # Score current transaction (-1 = anomaly, 1 = normal)
        current  = np.array([[amount, hour, day_of_week]])
        pred     = clf.predict(current)[0]
        # anomaly_score: more negative = more anomalous
        anomaly_score = clf.decision_function(current)[0]

        logger.info(
            f"[IsolationForest] userId={user_id} | "
            f"prediction={pred} | score={anomaly_score:.4f} | "
            f"trained on {len(history)} samples"
        )

        if pred == -1:
            if anomaly_score < -0.2:
                score   += 3
                reasons.append(
                    f"🤖 ML (Isolation Forest): Strong anomaly detected "
                    f"(score={anomaly_score:.3f}, trained on {len(history)} transactions)"
                )
            else:
                score   += 2
                reasons.append(
                    f"🤖 ML (Isolation Forest): Mild anomaly detected "
                    f"(score={anomaly_score:.3f})"
                )
    except Exception as e:
        logger.error(f"[IsolationForest] Error: {e}")

    return score, reasons

# ════════════════════════════════════════════════════════════════
# MAIN /analyze ENDPOINT
# ════════════════════════════════════════════════════════════════
@app.route("/analyze", methods=["POST"])
def analyze():
    try:
        data = request.get_json()
        if not data:
            return jsonify({"error": "Empty request body"}), 400

        amount      = float(data.get("amount", 0))
        hour        = int(data.get("hour", 12))
        device      = str(data.get("device", "trusted")).lower()
        ip          = str(data.get("ip", ""))
        avg_amount  = float(data.get("avgAmount", amount))
        tx_hr       = int(data.get("txLastHour", 0))
        tx_day      = int(data.get("txLastDay", 0))
        user_id     = str(data.get("userId", "0"))
        day_of_week = datetime.now().weekday()  # 0=Mon, 6=Sun

        logger.info(
            f"Analyzing → userId={user_id} ₹{amount} "
            f"hour={hour} device={device} ip={ip}"
        )

        score   = 0
        reasons = []

        # ── CHECK 1: Amount vs user average ──────────────────────
        if avg_amount > 0:
            ratio = amount / avg_amount
            if ratio >= 3.0:
                score += 3
                reasons.append(
                    f"💰 Amount ₹{amount:.0f} is {ratio:.1f}x "
                    f"above your average ₹{avg_amount:.0f}"
                )
            elif ratio >= 2.0:
                score += 2
                reasons.append(
                    f"💰 Amount ₹{amount:.0f} is {ratio:.1f}x "
                    f"above your average ₹{avg_amount:.0f}"
                )

        # ── CHECK 2: Transaction hour ─────────────────────────────
        if hour < SAFE_HOUR_START or hour > SAFE_HOUR_END:
            score += 1
            reasons.append(f"🕐 Unusual hour: transaction at {hour}:00")
        if 0 <= hour <= 4:
            score += 1
            reasons.append(f"🌙 Midnight window: {hour}:00 AM")

        # ── CHECK 3: Frequency ────────────────────────────────────
        if tx_hr >= MAX_TX_PER_HOUR:
            score += 3
            reasons.append(
                f"⚡ {tx_hr} transactions in last 1 hour "
                f"(limit: {MAX_TX_PER_HOUR})"
            )
        if tx_day >= MAX_TX_PER_DAY:
            score += 2
            reasons.append(
                f"📊 {tx_day} transactions today "
                f"(limit: {MAX_TX_PER_DAY})"
            )

        # ── CHECK 4: Device ───────────────────────────────────────
        if device == "untrusted":
            score += 2
            reasons.append("📱 Transaction from untrusted device")

        # ── CHECK 5: GeoVelocity (Impossible Travel) ──────────────
        score, reasons = check_geovelocity(
            user_id, ip, score, reasons
        )

        # ── CHECK 6: Isolation Forest (ML) ────────────────────────
        score, reasons = check_isolation_forest(
            user_id, amount, hour, day_of_week,
            avg_amount, score, reasons
        )

        # ── Risk classification ───────────────────────────────────
        if score >= HIGH_SCORE:
            anomaly    = True
            risk_level = "HIGH"
        elif score >= MEDIUM_SCORE:
            anomaly    = True
            risk_level = "MEDIUM"
        else:
            anomaly    = False
            risk_level = "LOW"

        logger.info(
            f"Result → anomaly={anomaly} | risk={risk_level} | "
            f"score={score} | reasons={reasons}"
        )

        return jsonify({
            "anomaly":   anomaly,
            "riskLevel": risk_level,
            "reasons":   "; ".join(reasons),
            "score":     score
        }), 200

    except Exception as e:
        logger.error(f"Unexpected error: {e}")
        return jsonify({"error": "Internal server error"}), 500


# ── Health check ─────────────────────────────────────────────────
@app.route("/health", methods=["GET"])
def health():
    return jsonify({
        "status":   "UP",
        "service":  "TwinShield CTI Engine v3.0",
        "features": ["z-score", "geovelocity", "isolation-forest"],
        "time":     datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    }), 200


if __name__ == "__main__":
    print("=" * 58)
    print("  TwinShield CTI Engine v3.0 RUNNING")
    print("  Features: GeoVelocity + Isolation Forest + Z-Score")
    print("  POST http://127.0.0.1:5000/analyze")
    print("  GET  http://127.0.0.1:5000/health")
    print("=" * 58)
    app.run(host="127.0.0.1", port=5000, debug=True)
