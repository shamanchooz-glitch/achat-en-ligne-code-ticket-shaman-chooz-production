# ============================================================
#  SHAMAN LIVE : le routeur envoie son etat a l'application
#  (connectes, appareils, tickets, forfaits, journal, CPU...)
#  ET signale en temps reel chaque ticket qui vient de servir
#  (l'application le marque "utilise" aussitot).
#  UN SEUL script remplace l'ancien "shaman-sync" (supprime plus bas).
#  Colle TOUT ce fichier dans le Terminal du MikroTik.
#  Avant de coller : remplace METTEZ_ICI_LE_MOT_DE_PASSE
#  (mot de passe du compte routeur@shamanchooz.wifi cree dans
#  Firebase > Authentication > Users).
# ============================================================

/system script remove [find name="shaman-live"]
/system script add name=shaman-live policy=read,write,test,policy,sensitive source={
:global shamanLiveTok
:global shamanLiveRun
:global shamanLiveBusy
:global shamanSeen
:if ([:typeof $shamanLiveRun] != "num") do={ :set shamanLiveRun 0 }
:if ([:typeof $shamanSeen] != "str" || [:len $shamanSeen] > 3000) do={ :set shamanSeen "," }
:if ([:typeof $shamanLiveBusy] != "num") do={ :set shamanLiveBusy 0 }
:if ($shamanLiveBusy > 0 && $shamanLiveBusy < 6) do={
  :set shamanLiveBusy ($shamanLiveBusy + 1)
} else={
  :set shamanLiveBusy 1
  :do {
    :local pid "achat-de-code-ticket-en-ligne"
    :local key "AIzaSyDvVEN68EduHLRZ_LVUfQCYjXTGs-A9ygQ"
    :local mail "routeur@shamanchooz.wifi"
    :local pass "METTEZ_ICI_LE_MOT_DE_PASSE"
    :local run $shamanLiveRun
    :set shamanLiveRun ($run + 1)

    # nettoie un texte (garde seulement des caracteres sans danger)
    :local C do={
      :if ([:typeof $1] = "nil" || [:typeof $1] = "nothing") do={ :return "" }
      :local ok "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 .:,_-/()+=@<>*#!%"
      :local src [:tostr $1]
      :local out ""
      :local n [:len $src]
      :if ($n > 90) do={ :set n 90 }
      :if ($n > 0) do={
        :for k from=0 to=($n - 1) do={
          :local c [:pick $src $k ($k + 1)]
          :if ([:typeof [:find $ok $c]] = "num") do={ :set out ($out . $c) }
        }
      }
      :return $out
    }

    # envoie un document a Firestore (collection mk_live)
    :local P do={
      :local body ("{\"writes\":[{\"update\":{\"name\":\"projects/" . $pid . "/databases/(default)/documents/mk_live/" . $doc . "\",\"fields\":{\"d\":{\"stringValue\":\"" . $data . "\"},\"n\":{\"integerValue\":\"" . $cnt . "\"}}},\"updateTransforms\":[{\"fieldPath\":\"ts\",\"setToServerValue\":\"REQUEST_TIME\"}]}]}")
      :do {
        /tool fetch url=("https://firestore.googleapis.com/v1/projects/" . $pid . "/databases/(default)/documents:commit") http-method=post http-header-field=("Content-Type: application/json,Authorization: Bearer " . $tok) http-data=$body output=none check-certificate=no
        :return true
      } on-error={ :return false }
    }

    # garde seulement les caracteres sains d'un code ticket (lettres, chiffres, _ et -)
    :local K do={
      :local ok "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-"
      :local src [:tostr $1]
      :local out ""
      :local n [:len $src]
      :if ($n > 30) do={ :set n 30 }
      :if ($n > 0) do={
        :for k from=0 to=($n - 1) do={
          :local c [:pick $src $k ($k + 1)]
          :if ([:typeof [:find $ok $c]] = "num") do={ :set out ($out . $c) }
        }
      }
      :return $out
    }

    # signale a l'application qu'un ticket vient de servir (collection mk_usage)
    :local U do={
      :local body ("{\"writes\":[{\"update\":{\"name\":\"projects/" . $pid . "/databases/(default)/documents/mk_usage/" . $code . "\",\"fields\":{\"code\":{\"stringValue\":\"" . $code . "\"},\"fin\":{\"stringValue\":\"" . $fin . "\"}}}}]}")
      :do {
        /tool fetch url=("https://firestore.googleapis.com/v1/projects/" . $pid . "/databases/(default)/documents:commit") http-method=post http-header-field=("Content-Type: application/json,Authorization: Bearer " . $tok) http-data=$body output=none check-certificate=no
        :return true
      } on-error={ :return false }
    }

    # connexion du compte routeur (jeton valable 1 h, renouvele toutes les 45 min)
    :if ([:typeof $shamanLiveTok] != "str" || [:len $shamanLiveTok] < 20 || ($run % 90) = 0) do={
      :local r [/tool fetch url=("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword" . "\3F" . "key=" . $key) http-method=post http-header-field="Content-Type: application/json" http-data=("{\"email\":\"" . $mail . "\",\"password\":\"" . $pass . "\",\"returnSecureToken\":true}") output=user as-value check-certificate=no]
      :local j [:deserialize from=json value=($r->"data")]
      :set shamanLiveTok ($j->"idToken")
    }

    # ---------- 0) Tickets qui viennent de servir -> signal "utilise" (temps reel) ----------
    # un ticket est "utilise" des qu'il apparait dans la liste des connectes.
    # la date de fin de validite est lue dans le commentaire que Mikhmon ecrit a la 1re connexion.
    :local sent 0
    :foreach a in=[/ip hotspot active find] do={
      :if ($sent < 6) do={
        :local code [$K [/ip hotspot active get $a user]]
        :if ([:len $code] > 0 && [:typeof [:find $shamanSeen ("," . $code . ",")]] != "num") do={
          :local fin ""
          :local ids [/ip hotspot user find where name=$code]
          :if ([:len $ids] > 0) do={
            :local cm [$C [/ip hotspot user get [:pick $ids 0] comment]]
            :if ([:len $cm] >= 19 && [:pick $cm 4 5] = "-" && [:pick $cm 7 8] = "-" && [:pick $cm 10 11] = " ") do={ :set fin [:pick $cm 0 19] }
          }
          # pas de date apres 1 minute de connexion : on signale quand meme (fin inconnue)
          :if ([:len $fin] = 0) do={
            :if ([/ip hotspot active get $a uptime] > 00:01:00) do={ :set fin "0000-00-00 00:00:00" }
          }
          :if ([:len $fin] = 19) do={
            :set sent ($sent + 1)
            :if ([$U pid=$pid code=$code fin=$fin tok=$shamanLiveTok] = true) do={
              :set shamanSeen ($shamanSeen . $code . ",")
              :log info ("shaman-live: ticket " . $code . " utilise, signale a l'application")
            }
          }
        }
      }
    }

    # ---------- 1) Connectes en ce moment ----------
    :local rows ""
    :local cnt 0
    :local tot [/ip hotspot active print count-only]
    :foreach u in=[/ip hotspot active print as-value] do={
      :if ($cnt < 35) do={
        # temps deja consomme par le ticket sur le reseau (sessions terminees) -> 8e champ
        :local tu "0s"
        :local uid [/ip hotspot user find where name=($u->"user")]
        :if ([:len $uid] > 0) do={ :set tu [/ip hotspot user get [:pick $uid 0] uptime] }
        :set rows ($rows . [$C ($u->"user")] . "|" . [$C ($u->"address")] . "|" . [$C ($u->"mac-address")] . "|" . [$C ($u->"uptime")] . "|" . [$C ($u->"session-time-left")] . "|" . (($u->"bytes-in") / 1024) . "|" . (($u->"bytes-out") / 1024) . "|" . [$C $tu] . "~")
        :set cnt ($cnt + 1)
      }
    }
    :local okA [$P pid=$pid doc="active" data=$rows cnt=$tot tok=$shamanLiveTok]

    # ---------- 2) Appareils detectes ----------
    :set rows ""
    :set cnt 0
    :local ht [/ip hotspot host print count-only]
    :foreach h in=[/ip hotspot host print as-value] do={
      :if ($cnt < 35) do={
        :local a "0"
        :local b "0"
        :if (($h->"authorized") = true) do={ :set a "1" }
        :if (($h->"bypassed") = true) do={ :set b "1" }
        :set rows ($rows . [$C ($h->"mac-address")] . "|" . [$C ($h->"address")] . "|" . $a . "|" . $b . "|" . [$C ($h->"uptime")] . "|" . [$C ($h->"idle-time")] . "~")
        :set cnt ($cnt + 1)
      }
    }
    :local okH [$P pid=$pid doc="hosts" data=$rows cnt=$ht tok=$shamanLiveTok]

    # ---------- 3) Routeur + forfaits + journal (1 passage sur 2) ----------
    :local okS true
    :local okL true
    :if (($run % 2) = 0) do={
      :local head ("id=" . [$C [/system identity get name]] . "|bd=" . [$C [/system resource get board-name]] . "|ver=" . [$C [/system resource get version]] . "|up=" . [$C [/system resource get uptime]] . "|cpu=" . [/system resource get cpu-load] . "|fm=" . ([/system resource get free-memory] / 1048576) . "|tm=" . ([/system resource get total-memory] / 1048576) . "|au=" . $tot . "|ho=" . $ht . "|ut=" . [/ip hotspot user print count-only] . "|uu=" . [/ip hotspot user print count-only where uptime>0s] . "~")
      :foreach p in=[/ip hotspot user profile print as-value] do={
        :local pn ($p->"name")
        :set head ($head . [$C $pn] . "|" . [$C ($p->"rate-limit")] . "|" . [$C ($p->"shared-users")] . "|" . [$C ($p->"session-timeout")] . "|" . [/ip hotspot user print count-only where profile=$pn] . "~")
      }
      :set okS [$P pid=$pid doc="stats" data=$head cnt=1 tok=$shamanLiveTok]

      :set rows ""
      :local ids [/log find where topics~"hotspot"]
      :local tl [:len $ids]
      :local from 0
      :if ($tl > 25) do={ :set from ($tl - 25) }
      :if ($tl > 0) do={
        :foreach i in=[:pick $ids $from $tl] do={
          :set rows ($rows . [$C [/log get $i time]] . "|" . [$C [/log get $i message]] . "~")
        }
      }
      :set okL [$P pid=$pid doc="log" data=$rows cnt=$tl tok=$shamanLiveTok]
    }

    # si un envoi a echoue : on se reconnecte au prochain passage
    :if ($okA != true || $okH != true || $okS != true || $okL != true) do={
      :set shamanLiveTok ""
      :log warning "shaman-live: envoi vers l'application impossible (internet ? mot de passe ? regles Firestore ?)"
    }
  } on-error={
    :set shamanLiveTok ""
    :log warning "shaman-live: erreur dans le script"
  }
  :set shamanLiveBusy 0
}
}

# l'ancien script "shaman-sync" est remplace par celui-ci : on le supprime
/system scheduler remove [find where name="shaman-sync"]
/system script remove [find where name="shaman-sync"]
/system scheduler remove [find name="shaman-live"]
/system scheduler add name=shaman-live interval=30s start-time=startup policy=read,write,test,policy,sensitive on-event="/system script run shaman-live"
/system script run shaman-live
:log info "shaman-live: installation terminee"
