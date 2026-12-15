# Polityka prywatności (wersja robocza)
WERSJA ROBOCZA DO WERYFIKACJI PRAWNEJ — wersja 2026-12-15. Przed publikacją musi zostać uzupełniona i zatwierdzona przez specjalistę.

## W skrócie
- Aby korzystać z Recall, logujesz się adresem e-mail i hasłem albo kontem Google. Twoje materiały i postępy są przechowywane na Twoim urządzeniu.
- Nie pytamy o datę urodzenia ani szkołę. Zapisujemy tylko przedział wieku (np. „13–15”), aby aplikacja była dostosowana do wieku.
- Gdy korzystasz z funkcji AI, tekst potrzebny do danego zapytania trafia na nasz serwer i do dostawcy AI, aby przygotować odpowiedź.

## Co przetwarzamy i dlaczego
- Zapytania do nauki (temat, ustawienia oraz tekst wpisany lub odczytany ze zdjęcia/PDF na Twoim telefonie): aby tworzyć quizy, fiszki, notatki i odpowiedzi nauczyciela.
- Pamięć nauki (nazwy trudnych zagadnień i proste liczniki): przechowywana na urządzeniu i wysyłana z zapytaniami do Nauczyciela AI, quizów i Trybu Paniki, aby mogły skupić się na Twoich słabych punktach. To podstawowa część usługi; usunięcie danych (Ustawienia → Usuń wszystkie moje dane) ją kasuje.
- Twoje konto (adres e-mail, a przy logowaniu przez Google także imię i identyfikator konta udostępniane przez Google): aby Cię zalogować, zachować Twój plan i liczyć limity uczciwego użytkowania dla konta. Hasła obsługuje Google Firebase Authentication; Recall nigdy ich nie widzi ani nie przechowuje. Nasz serwer otrzymuje krótko ważny token logowania i używa z niego tylko identyfikatora konta.
- Losowy identyfikator aplikacji: do limitów uczciwego użytkowania i ochrony przed nadużyciami. Nie jest powiązany z Twoją tożsamością i jest resetowany po usunięciu danych.
- Adres IP Twojej sieci: do ochrony przed nadużyciami. W przypadku jednej darmowej lekcji wideo przechowujemy go wyłącznie jako jednokierunkowy skrót (hash) w liczniku, który jest usuwany po 30 dniach.
- Token subskrypcji z Google Play (tylko plany płatne): aby potwierdzić plan.
- Lekcje głosowe korzystają z usług mowy Twojego telefonu; serwer Recall otrzymuje tylko tekst.
- Zdjęcia i PDF-y są zamieniane na tekst na Twoim telefonie. Same obrazy nie są wysyłane.

## Odbiorcy danych
- Dostawca hostingu: [nazwa, region].
- Dostawca AI: [np. Groq, Inc. — region, okres przechowywania, czy dane służą do trenowania: DO SPRAWDZENIA].
- Dostawca głosu dla mówionych odpowiedzi nauczyciela (Pro i Ultra): Microsoft Azure Speech (region UE). Wysyłany jest wyłącznie tekst odpowiedzi nauczyciela, nigdy słowa ani nagrania ucznia. W planie darmowym używany jest głos telefonu. [Prawnik: potwierdzić warunki i przetwarzanie danych przez Microsoft.]
- Dostawca awatara wideo (lekcje wideo: Ultra i jedna darmowa lekcja): [np. Simli — DO SPRAWDZENIA].
- Google Play (płatności).
- Google Firebase Authentication (konta i logowanie): Google LLC / Google Ireland. [Prawnik: potwierdzić warunki przetwarzania danych Firebase, region i przekazywanie danych.]
- [Prawnik: potwierdzić przekazywanie danych poza EOG i zabezpieczenia.]

## Okres przechowywania
- Na urządzeniu: do czasu usunięcia (Ustawienia → Usuń wszystkie moje dane).
- Twoje konto: do czasu usunięcia (Ustawienia → Konto → Usuń konto). Usuwa to konto i to, co nasz serwer dla niego przechowuje. Płatną subskrypcję trzeba osobno anulować w Google Play.
- Na naszym serwerze: treść zapytań nie jest przechowywana, z wyjątkiem anonimowych kopii zgłoszonych pytań, przechowywanych do 90 dni w celu kontroli jakości. Liczniki użycia wygasają automatycznie.

## Twoje prawa
- Dostęp, usunięcie, sprzeciw i skarga do organu nadzorczego (w Polsce: Prezes UODO). Kontakt: [e-mail].
- Dzieci: rodzice lub opiekunowie mogą wykonywać te prawa w imieniu dziecka.

## Reklamy
- Aplikacja nie zawiera narzędzi analitycznych.
- W planie darmowym Google AdMob wyświetla maksymalnie 4 reklamy pełnoekranowe dziennie, wyłącznie po ukończonym quizie lub sesji fiszek — nigdy podczas nauki, rozmowy z Nauczycielem AI ani w Trybie Paniki, i nigdy w planach Pro i Ultra.
- Reklamy są ograniczone do treści dla wszystkich (G). Osoby poniżej 16 lat otrzymują reklamy niespersonalizowane; dzieci poniżej 13 lat są oznaczane jako odbiorcy dziecięcy. Recall nie korzysta z identyfikatora reklamowego.
- W UE przed wyświetleniem reklam prosimy o zgodę w formularzu zgody Google.
- Google AdMob przetwarza dane, takie jak adres IP urządzenia i interakcje z reklamami, zgodnie z własnymi zasadami Google: [prawnik potwierdzi treść i link].
