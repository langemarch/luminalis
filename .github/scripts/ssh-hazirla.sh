#!/usr/bin/env bash
# GitHub Secrets'taki bilgilerle sunucuya SSH baglantisini hazirlar.
set -euo pipefail

for ad in EC2_HOST EC2_USER EC2_SSH_KEY EC2_HOST_FINGERPRINT; do
  if [ -z "${!ad:-}" ]; then
    echo "::error::$ad eksik. GitHub > Settings > Secrets and variables > Actions kismina ekle."
    exit 1
  fi
done

umask 077
mkdir -p ~/.ssh
printf '%s\n' "$EC2_SSH_KEY" | tr -d '\r' > ~/.ssh/ec2.pem
if ! ssh-keygen -y -P '' -f ~/.ssh/ec2.pem > /dev/null 2>&1; then
  echo "::error::EC2_SSH_KEY gecersiz. luminalis-key.pem dosyasinin tamamini (BEGIN ve END satirlari dahil) yapistir."
  exit 1
fi

# Baglandigimiz makine gercekten bizim sunucu mu? Parmak izi tutmazsa durur.
ssh-keyscan -T 15 -t ed25519 "$EC2_HOST" > ~/.ssh/aday 2>/dev/null || true
if [ ! -s ~/.ssh/aday ]; then
  echo "::error::Sunucuya ulasilamadi (EC2_HOST yanlis ya da sunucu kapali)."
  exit 1
fi
gelen=$(ssh-keygen -lf ~/.ssh/aday | awk '{print $2}' | head -1)
if [ "$gelen" != "$(echo "$EC2_HOST_FINGERPRINT" | tr -d '[:space:]')" ]; then
  echo "::error::Sunucunun parmak izi EC2_HOST_FINGERPRINT ile ayni degil, yayin durduruldu."
  exit 1
fi
cat ~/.ssh/aday >> ~/.ssh/known_hosts

cat > ~/.ssh/config <<AYAR
Host ec2
  HostName $EC2_HOST
  User $EC2_USER
  IdentityFile ~/.ssh/ec2.pem
  IdentitiesOnly yes
  StrictHostKeyChecking yes
  ConnectTimeout 20
  ServerAliveInterval 15
AYAR
echo "SSH hazir."
