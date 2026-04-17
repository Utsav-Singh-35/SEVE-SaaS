#!/usr/bin/env python3
"""
Network Monitor - Detects data leaks by monitoring outgoing network traffic
"""
import sys
import json
import time

try:
    import psutil
except ImportError:
    print(json.dumps({'success': False, 'error': 'psutil not installed. Run: pip install psutil'}))
    sys.exit(1)

# Private IP ranges — connections to these are not flagged as external
PRIVATE_RANGES = [
    '127.', '10.', '192.168.', '172.16.', '172.17.', '172.18.',
    '172.19.', '172.20.', '172.21.', '172.22.', '172.23.', '172.24.',
    '172.25.', '172.26.', '172.27.', '172.28.', '172.29.', '172.30.',
    '172.31.', '::1', 'fe80'
]

def is_external(ip):
    return not any(ip.startswith(p) for p in PRIVATE_RANGES)

class NetworkMonitor:
    def __init__(self):
        self.connections = {}   # key -> connection data
        self.alerts = []
        self.process_cache = {}

    def get_process_name(self, pid):
        if pid in self.process_cache:
            return self.process_cache[pid]
        try:
            name = psutil.Process(pid).name()
            self.process_cache[pid] = name
            return name
        except Exception:
            return 'unknown'

    def monitor_connections(self, duration=60):
        print(json.dumps({'status': 'monitoring', 'duration': duration}), flush=True)

        start_time = time.time()
        check_interval = 3

        while time.time() - start_time < duration:
            try:
                try:
                    all_conns = psutil.net_connections(kind='inet')
                except psutil.AccessDenied:
                    print(json.dumps({
                        'error': 'Access denied. Run as Administrator to monitor network connections.'
                    }), flush=True)
                    break

                for conn in all_conns:
                    try:
                        if conn.status != 'ESTABLISHED' or not conn.raddr:
                            continue
                        if not is_external(conn.raddr.ip):
                            continue

                        key = f"{conn.pid}_{conn.raddr.ip}_{conn.raddr.port}"

                        if key not in self.connections:
                            self.connections[key] = {
                                'pid': conn.pid,
                                'process': self.get_process_name(conn.pid),
                                'remote_ip': conn.raddr.ip,
                                'remote_port': conn.raddr.port,
                                'local_port': conn.laddr.port if conn.laddr else 0,
                                'first_seen': time.time(),
                                'last_seen': time.time(),
                                'hits': 0,
                            }
                            # Emit new connection event immediately
                            print(json.dumps({
                                'connection': {
                                    'process': self.connections[key]['process'],
                                    'pid': conn.pid,
                                    'destination': f"{conn.raddr.ip}:{conn.raddr.port}",
                                    'local_port': self.connections[key]['local_port'],
                                    'timestamp': time.time()
                                }
                            }), flush=True)
                        else:
                            self.connections[key]['hits'] += 1
                            self.connections[key]['last_seen'] = time.time()

                        self._check_alert(self.connections[key])

                    except (psutil.NoSuchProcess, psutil.AccessDenied):
                        continue

            except Exception as e:
                print(json.dumps({'error': str(e)}), flush=True)

            time.sleep(check_interval)

        # Emit final summary
        top_connections = sorted(
            self.connections.values(),
            key=lambda c: c['hits'],
            reverse=True
        )[:20]

        return {
            'success': True,
            'alerts': self.alerts,
            'total_alerts': len(self.alerts),
            'connections_monitored': len(self.connections),
            'top_connections': [
                {
                    'process': c['process'],
                    'pid': c['pid'],
                    'destination': f"{c['remote_ip']}:{c['remote_port']}",
                    'hits': c['hits'],
                    'duration_s': round(c['last_seen'] - c['first_seen'], 1),
                    'riskLevel': 'low'
                }
                for c in top_connections
            ]
        }

    def _check_alert(self, c):
        elapsed = time.time() - c['first_seen']
        if elapsed < 1:
            return

        rate = c['hits'] / elapsed

        # Thresholds — realistic for actual detection
        # >5 reconnects/sec to same external endpoint = suspicious
        if rate > 5 and c['hits'] > 10:
            severity = 'critical' if rate > 20 else 'high' if rate > 10 else 'medium'
            alert_key = f"{c['pid']}_{c['remote_ip']}_{c['remote_port']}"

            if not any(a.get('_key') == alert_key for a in self.alerts):
                alert = {
                    '_key': alert_key,
                    'type': 'high_frequency_connection',
                    'process': c['process'],
                    'pid': c['pid'],
                    'destination': f"{c['remote_ip']}:{c['remote_port']}",
                    'rate': round(rate, 2),
                    'hits': c['hits'],
                    'severity': severity,
                    'riskLevel': severity.capitalize(),
                    'timestamp': time.time(),
                    'time': time.strftime('%I:%M:%S %p')
                }
                self.alerts.append(alert)
                print(json.dumps({'alert': alert}), flush=True)


def monitor_network_traffic(duration=60):
    try:
        return NetworkMonitor().monitor_connections(duration)
    except Exception as e:
        return {'success': False, 'error': f"Monitoring failed: {str(e)}"}


if __name__ == '__main__':
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument('--duration', type=int, default=60)
    args = parser.parse_args()
    result = monitor_network_traffic(args.duration)
    print(json.dumps(result))
