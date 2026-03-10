(function () {
  const COLLECTION_NAME = "bank_receipt_templates";

  const DICTIONARIES = {"DATES_ES_FULL":{"enero":"01","febrero":"02","marzo":"03","abril":"04","mayo":"05","junio":"06","julio":"07","agosto":"08","septiembre":"09","setiembre":"09","octubre":"10","noviembre":"11","diciembre":"12","a. m.":"AM","p. m.":"PM","a.m.":"AM","p.m.":"PM","a. m.":"AM","p. m.":"PM"},"MONTHS_ES_SHORT":{"Ene":"01","Feb":"02","Mar":"03","Abr":"04","May":"05","Jun":"06","Jul":"07","Ago":"08","Sep":"09","Oct":"10","Nov":"11","Dic":"12"}};

  const templates = [{"code":"BBVA_DEBIT_CARD","enabled":true,"shortDescription":"Consumo con tarjeta","description":"Consumo con tarjeta BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["Has realizado un consumo con tu tarjeta BBVA"]},"extraction":{"recipient":{"regex":"Comercio\\s*:?\\s*(.+?)(?=\\s+(?:Monto|Fecha|Forma|Este))","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s*:?\\s*([0-9]+(?:[.,][0-9]{2})?)\\s*Moneda\\s*:?\\s*(PEN|USD|S/|US\\$)","amountGroup":1,"currencyGroup":2},"date":{"regex":"Fecha\\s*:?\\s*(\\d{2}/\\d{2}/\\d{4})\\s*Hora\\s*:?\\s*(\\d{2}:\\d{2}:\\d{2})","mode":"SPLIT_DATE_TIME","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","pattern":"dd/MM/yyyy HH:mm:ss","locale":"es-PE","zoneId":"America/Lima"}}},{"code":"BBVA_PLIN","enabled":true,"shortDescription":"PLIN","description":"Transferencia PLIN BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["Constancia de operación transferencia PLIN"]},"extraction":{"recipient":{"regex":"Plineaste\\s*(?:S/|\\$)\\s*[0-9.,]+\\s*a\\s+(.+?)(?=\\s+Detalles)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Plineaste\\s*(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{1,2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha y hora:\\s*(\\d+ de \\w+, \\d{4} \\d{2}:\\d{2})","group":1,"mode":"LOCAL_DATE_TIME","pattern":"d 'de' MM, yyyy HH:mm","locale":"es-PE","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BBVA_PLIN_MERCHANT_QR","enabled":true,"shortDescription":"PLIN QR","description":"Pago a comercio con QR BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["BBVA - Constancia de pago a comercios con QR","Constancia de pago a comercios con QR"]},"extraction":{"recipient":{"regex":"Comercio\\s+(.+?)(?=\\s+Forma de pago)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha(?:\\s+de\\s+la\\s+operación|\\s+y\\s+hora)?\\s*(\\d{1,2} de \\p{L}+, \\d{4}(?: \\d{2}:\\d{2})?)","group":1,"mode":"LOCAL_DATE","pattern":"d 'de' MM, yyyy","locale":"es-PE","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BBVA_SERVICE_PAYMENT","enabled":true,"shortDescription":"Pago de servicios","description":"Pago de servicios BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["BBVA - Constancia Pago de servicios"]},"extraction":{"recipient":{"regex":"Nombre\\s+(?:de\\s+)?servicio\\s+(.+?)(?=\\s+Descripción)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha y hora de la operación\\s*(\\d{2}\\s+\\w+,\\s+\\d{4}\\s+\\d{2}:\\d{2})","group":1,"mode":"LOCAL_DATE_TIME","pattern":"dd MM, yyyy HH:mm","locale":"es-PE","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"IBK_PLIN","enabled":true,"shortDescription":"PLIN","description":"Pago Plin Interbank","gmail":{"from":"servicioalcliente@netinterbank.com.pe","subjects":["Constancia de Pago Plin"]},"extraction":{"recipient":{"regex":"Destinatario\\s*:?\\s*(.+?)(?=\\s+Destino)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(?:Moneda\\s*y\\s*monto|Monto\\s*y\\s*moneda)\\s*:?\\s*(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4}\\s+\\d{2}:\\d{2}\\s+(?:AM|PM))","group":1,"mode":"LOCAL_DATE_TIME","pattern":"d MM yyyy hh:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"MONTHS_ES_SHORT"}}},{"code":"BCP_DEBIT_CARD","enabled":true,"shortDescription":"YAPE","description":"Consumo con Tarjeta de Débito BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Realizaste un consumo con tu Tarjeta de Débito BCP - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"Empresa\\s+(.+?)(?=\\s+N[úu]mero\\s+de\\s+operaci[oó]n)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(?:Total\\s+del\\s+consumo|Realizaste\\s+un\\s+consumo\\s+de)\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BCP_OTHER_BANKS","enabled":true,"shortDescription":"Transferencia a otro banco","description":"Transferencia desde BCP a otro banco","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Constancia de Transferencia a Otros Bancos - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"Enviado\\s+a\\s*:?\\s*(.+?)(?=\\s+(?:\\*{2,}\\s*\\d+|Banco\\s+destino|Moneda|Desde)\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Total\\s+cobrado\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BCP_THIRD_PARTY_TRANSFER","enabled":true,"shortDescription":"Transferencia BCP","description":"Transferencia a terceros BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Constancia de Transferencia a Terceros BCP - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"Enviado\\s+a\\s*:?\\s*(.+?)(?=\\s+(?:\\*{2,}\\s*\\d+|Banco\\s+destino|Moneda|Desde)\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s+transferido\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BCP_YAPE","enabled":true,"shortDescription":"YAPE","description":"Transferencia Yape","gmail":{"from":"notificaciones@yape.pe","subjects":["Por tu seguridad, te notificaremos por cada yapeo que realices"]},"extraction":{"recipient":{"regex":"Nombre\\s+del\\s+Beneficiario\\s*:?\\s*(.+?)(?=\\s+N(?:[°ºo]\\.?|[úu]mero)\\s+de\\s+operaci[oó]n\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s+de\\s+yapeo\\s*\\*?\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s+de\\s+la\\s+operaci[oó]n\\s*:?\\s*(\\d{1,2}\\s+\\p{L}+\\s+\\d{4})\\s*[-\\u2013\\u2014]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.[ \\u202F]?M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d MM uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BCP_YAPE_PAYMENT","enabled":true,"shortDescription":"Pago con Yape","description":"Pago a un comercio con Yape","gmail":{"from":"notificaciones@yape.pe","subjects":["Pago exitoso"]},"extraction":{"recipient":{"regex":"Tu\\s+pago\\s+en\\s+(.+?)(?=\\s+fue\\s+exitoso\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s+total\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+\\p{L}+\\s+\\d{4})\\s*[-\\u2013\\u2014]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.[ \\u202F]?M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d MM uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"EFECTIVA_TRANSFER","enabled":true,"shortDescription":"Transferencia Efectiva","description":"Transferencia a otro banco desde Financiera Efectiva","gmail":{"from":"notificaciones@efectiva.com.pe","subjects":["Constancia de operación - Transferencia a otros bancos"]},"extraction":{"recipient":{"regex":"Transfiriendo\\s+a\\s*:?\\s*(.+?)(?=\\s+(?:[0-9]{6,}\\s+)?Cuenta\\s+Origen\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"\\bMonto\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"\\bFecha\\s*:?\\s*(\\d{2}/\\d{2}/\\d{4})\\s+Hora\\s*:?\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))\\b","mode":"SPLIT_DATE_TIME","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","pattern":"dd/MM/uuuu h:mm a","locale":"en","zoneId":"America/Lima"}}}];

  const collection = db.getCollection(COLLECTION_NAME);

  function resolveDictionaryReferences(template) {
    if (!template.extraction || !template.extraction.date) {
      return template;
    }

    const date = template.extraction.date;
    const ref = date.replacementsRef;

    if (!ref) {
      return template;
    }

    const dictionary = DICTIONARIES[ref];

    if (!dictionary) {
      throw new Error("Dictionary not found: " + ref + " for template: " + template.code);
    }

    date.replacements = dictionary;
    delete date.replacementsRef;

    return template;
  }

  templates
    .map(resolveDictionaryReferences)
    .forEach((template) => {
      template.updatedAt = new Date();

      collection.updateOne(
        { code: template.code },
        {
          $set: template,
          $setOnInsert: {
            createdAt: new Date()
          }
        },
        { upsert: true }
      );

      print("Upserted bank receipt template: " + template.code);
    });

  print("Bank receipt templates were generated successfully.");
}());
