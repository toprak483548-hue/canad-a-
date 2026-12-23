# Galeri Yedekleme

Android uygulaması kullanıcının açık izni ve tek tuşla başlatmasıyla galerideki fotoğraf ve videoları sunucuya yedekler. Admin paneli yüklenen medyaları listeler ve indirir.

## Otomatik APK
GitHub Actions, main dalına her push yapıldığında veya Actions > Build Android APK > Run workflow ile çalıştırıldığında debug APK üretir. Sonuç, ilgili çalışmanın Artifacts bölümünde GaleriYedekleme-debug adıyla bulunur.

## Android uygulaması
Android Studio'da android klasörünü açın. Uygulamada HTTPS sunucu adresini ve sunucuda belirlenen yükleme anahtarını girin. Önce Android medya erişim iznini verin, ardından yedeklemeyi kendiniz başlatın. Android 14 ve üstünde tam galeri için izin ekranında tüm fotoğraf ve videolara erişim verilmelidir.

## Sunucu
server klasöründe npm install çalıştırın, .env.example dosyasını .env olarak kopyalayın, değerleri değiştirin ve npm start komutuyla başlatın. Gerçek kullanımda sunucuyu HTTPS üzerinden yayınlayın ve server/uploads klasörü için kalıcı disk kullanın. Admin paneli /admin adresindedir.

## Güvenlik
- Uygulama yalnızca kullanıcının Android medya erişim izni verdiği dosyaları ve uygulamada bizzat başlattığı yedeklemeyi işler.
- Kısmi medya izni verilirse tüm galeri yedeklenemez.
- APK içine gömülen ortak yükleme token'ı teknik olarak çıkarılabilir. Bu nedenle mevcut örnek yalnızca kontrollü test içindir; halka açık dağıtımdan önce kullanıcı bazlı, süreli yükleme anahtarı, hız/kota sınırı ve kötüye kullanım koruması eklenmelidir.
- Bu kaynak kodu henüz gerçek cihazda derlenip test edilmiş bir sürüm olarak kabul edilmemelidir; Actions derleme sonucu ayrıca kontrol edilmelidir.


## Kullanıcı adına göre ayırma
Uygulama yedekleme başlamadan önce 2-30 karakterlik bir kullanıcı adı ister. Bu ad her medya kaydıyla birlikte sunucuya gönderilir; yönetici panelinde dosyalar kullanıcı adı başlıkları altında ayrı ayrı listelenir. Kullanıcı adı kişinin beyan ettiği etikettir, doğrulanmış hesap/kimlik değildir; aynı adı başka biri de yazabilir.
