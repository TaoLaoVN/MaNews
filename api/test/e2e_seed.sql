DELETE FROM highlights; DELETE FROM articles;
INSERT INTO articles (id,url,source_id,category_id,title,published_at,takeaways,cluster_id) VALUES
('h1','https://x.test/1','vnexpress','the-thao','U23 Việt Nam thắng đậm U23 Thái Lan 3-0','2026-11-13T01:00:00Z','["a"]','h1'),
('m1','https://x.test/2','tuoitre','the-thao','Báo Thái Lan nói gì khi U23 thua đậm Việt Nam','2026-11-13T01:30:00Z','["a"]','h1'),
('t1','https://x.test/3','dantri','the-thao','Lịch thi đấu của U23 Việt Nam tại giải Gia Lai VTV Cup','2026-11-13T02:00:00Z','["a"]','t1'),
('t2','https://x.test/4','thanhnien','the-thao','HLV U23 Việt Nam cảm ơn học trò sau trận thắng','2026-11-13T03:00:00Z','["a"]','t2'),
('x1','https://x.test/5','vnexpress','kinh-te','Giá xăng tăng mạnh từ chiều nay','2026-11-13T04:00:00Z','["a"]','x1'),
('x2','https://x.test/6','vietnamnet','kinh-te','Giá vàng hôm nay tăng mạnh','2026-11-13T05:00:00Z','["a"]','x2'),
('x3','https://x.test/7','vnexpress','thoi-su','Mưa lớn gây sạt lở ở Quảng Ngãi','2026-11-13T06:00:00Z','["a"]','x3');
