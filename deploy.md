# Deploy production

## Đường dẫn production

| Thành phần | Đường dẫn |
| --- | --- |
| Source | `/opt/apps/hoadon` |
| Database repository | `/opt/apps/hoadon_db` |
| JAR chạy | `/opt/hoadon-prod/app.jar` |
| Service | `hoadon` |
| Env production | `/etc/hoadon/hoadon.env` |
| Database | `hoadon_database` |

## Cập nhật source

Sau khi push source mới lên nhánh `main`, chạy trực tiếp trên VPS:

```bash
sudo /usr/local/sbin/hoadon-deploy
```

Script pull source, build frontend/backend, thay JAR, restart service,
health-check và tự rollback JAR nếu bản mới không chạy được. Lệnh này không
thay đổi database.

Xem log khi lỗi:

```bash
sudo systemctl status hoadon --no-pager
sudo journalctl -u hoadon -n 100 --no-pager
```

## Cập nhật database

Sau khi push `hoadon_database.bak` mới lên repository `hoadon_db`, kiểm tra:

```bash
sudo /usr/local/sbin/hoadon-db-deploy --check
```

Nếu kiểm tra thành công, restore database:

```bash
sudo /usr/local/sbin/hoadon-db-deploy
```

Lệnh restore thay toàn bộ database production. Script tự backup database hiện
tại, restore bản mới, health-check và rollback database nếu có lỗi.

## Cập nhật đồng thời source và database

Chỉ dùng khi JAR mới và database mới bắt buộc đi cùng nhau:

```bash
sudo /usr/local/sbin/hoadon-db-deploy --with-jar /opt/hoadon-prod/app.jar.candidate
```

## Cấu hình

- Local dùng `.env` trong repository.
- Production dùng `/etc/hoadon/hoadon.env`, quyền `600`.
- Không chép nguyên `.env` local lên VPS vì domain, upload path và callback
  production khác nhau.
- Không cần sửa `application.properties` khi chỉ đổi giá trị môi trường.
