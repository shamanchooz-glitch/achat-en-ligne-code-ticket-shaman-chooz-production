# ============================================================
#  SHAMAN RADAR : alimente l'onglet « Retrouver un telephone perdu »
#  Envoie toutes les 30 s : force du signal Wi-Fi de chaque appareil,
#  noms des appareils (DHCP) et historique des connexions par ticket (Mikhmon).
#  PREREQUIS : le script « shaman-live » doit deja etre installe
#  (ce script reutilise sa connexion, pas besoin de mot de passe ici).
#  Colle TOUT ce fichier dans le Terminal du MikroTik.
# ============================================================

/system script remove [find name="shaman-radar"]
/system script add name=shaman-radar policy=read,write,test,policy,sensitive source={
:global shamanLiveTok
:if ([:typeof $shamanLiveTok] = "str" && [:len $shamanLiveTok] > 20) do={
  :do {
    :local pid "achat-de-code-ticket-en-ligne"

    # nettoie un texte ; le 2e jeu (H) garde plus de caracteres et remplace | par ;
    :local C do={
      :if ([:typeof $1] = "nil" || [:typeof $1] = "nothing") do={ :return "" }
      :local ok "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 .:,_-/()+=@<>*#!%"
      :local src [:tostr $1]
      :local out ""
      :local n [:len $src]
      :if ($n > 60) do={ :set n 60 }
      :if ($n > 0) do={
        :for k from=0 to=($n - 1) do={
          :local c [:pick $src $k ($k + 1)]
          :if ([:typeof [:find $ok $c]] = "num") do={ :set out ($out . $c) }
        }
      }
      :return $out
    }
    :local H do={
      :local ok "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 .:,_-/()+=@;"
      :local src [:tostr $1]
      :local out ""
      :local n [:len $src]
      :if ($n > 160) do={ :set n 160 }
      :if ($n > 0) do={
        :for k from=0 to=($n - 1) do={
          :local c [:pick $src $k ($k + 1)]
          :if ($c = "|") do={ :set c ";" }
          :if ([:typeof [:find $ok $c]] = "num") do={ :set out ($out . $c) }
        }
      }
      :return $out
    }

    # 1) appareils connectes en Wi-Fi + force du signal (RouterOS 7, paquet wifi)
    :local wr ""
    :local cnt 0
    :do {
      :foreach w in=[/interface wifi registration-table print as-value] do={
        :if ($cnt < 30) do={
          :set wr ($wr . [$C ($w->"mac-address")] . "|" . [$C ($w->"signal")] . "|" . [$C ($w->"ssid")] . "|" . [$C ($w->"interface")] . "|" . [$C ($w->"uptime")] . "~")
          :set cnt ($cnt + 1)
        }
      }
    } on-error={ }

    # 1b) port du routeur par appareil (maison ou borne exterieure)
    :local bh ""
    :local nb 0
    :do {
      :foreach b in=[/interface bridge host find where !local] do={
        :if ($nb < 60) do={
          :set bh ($bh . [$C [/interface bridge host get $b mac-address]] . "|" . [$C [/interface bridge host get $b on-interface]] . "~")
          :set nb ($nb + 1)
        }
      }
    } on-error={ }

    # 2) appareils connus du DHCP : nom, IP, derniere vue
    :local lr ""
    :local nl 0
    :do {
      :foreach l in=[/ip dhcp-server lease print as-value] do={
        :if ($nl < 40) do={
          :set lr ($lr . [$C ($l->"mac-address")] . "|" . [$C ($l->"host-name")] . "|" . [$C ($l->"address")] . "|" . [$C ($l->"last-seen")] . "|" . [$C ($l->"status")] . "~")
          :set nl ($nl + 1)
        }
      }
    } on-error={ }

    # 3) historique des connexions par ticket (ventes enregistrees par Mikhmon) : 40 dernieres
    :local hr ""
    :do {
      :local ids [/system script find where comment="mikhmon"]
      :local tl [:len $ids]
      :local from 0
      :if ($tl > 40) do={ :set from ($tl - 40) }
      :if ($tl > 0) do={
        :foreach i in=[:pick $ids $from $tl] do={
          :set hr ($hr . [$H [/system script get $i name]] . "~")
        }
      }
    } on-error={ }

    :local data ($wr . "^" . $lr . "^" . $hr . "^" . $bh)
    :local body ("{\"writes\":[{\"update\":{\"name\":\"projects/" . $pid . "/databases/(default)/documents/mk_live/radar\",\"fields\":{\"d\":{\"stringValue\":\"" . $data . "\"},\"n\":{\"integerValue\":\"" . $cnt . "\"}}},\"updateTransforms\":[{\"fieldPath\":\"ts\",\"setToServerValue\":\"REQUEST_TIME\"}]}]}")
    /tool fetch url=("https://firestore.googleapis.com/v1/projects/" . $pid . "/databases/(default)/documents:commit") http-method=post http-header-field=("Content-Type: application/json,Authorization: Bearer " . $shamanLiveTok) http-data=$body output=none check-certificate=no
  } on-error={
    :log warning "shaman-radar: envoi impossible (internet ? shaman-live installe ? regles Firestore ?)"
  }
}
}

/system scheduler remove [find name="shaman-radar"]
/system scheduler add name=shaman-radar interval=30s start-time=startup policy=read,write,test,policy,sensitive on-event="/system script run shaman-radar"
/system script run shaman-radar
:log info "shaman-radar: installation terminee"
