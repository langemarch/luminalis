#!/usr/bin/env bash
set -euo pipefail

echo "=== 1. Swap Bellek Kontrolü (Free Tier 1GB RAM koruması) ==="
if [ ! -f /swapfile ]; then
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
  echo "2 GB swap eklendi."
else
  echo "Swap zaten aktif."
fi

echo "=== 2. Docker & Docker Compose Kurulumu ==="
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER" || true
fi

echo "=== 3. Luminalis (MySQL + Spring Boot + Caddy HTTPS) Başlatılıyor ==="
cd /opt/luminalis
# Sunucuda eski PostgreSQL varsa kayitlari once MySQL'e tasir; yoksa hicbir sey yapmaz
bash postgres-mysql-tasi.sh
sudo docker compose -f docker-compose.aws.yml --env-file .env up -d --build
sudo docker compose -f docker-compose.aws.yml ps
echo "=== KURULUM TAMAMLANDI ==="
