(function () {
  const banks = [
    { _id: "BBVA", name: "BBVA" },
    { _id: "BCP", name: "BCP" },
    { _id: "IBK", name: "Interbank" },
    { _id: "EFECTIVA", name: "Financiera Efectiva" }
  ];

  db.getCollection("banks").bulkWrite(banks.map(({ _id, name }) => ({
    updateOne: {
      filter: { _id },
      update: { $set: { name }, $setOnInsert: { enabled: true } },
      upsert: true
    }
  })));
}());

(function () {
  const COLLECTION_NAME = "bank_receipt_templates";

  const DICTIONARIES = {"DATES_ES_FULL":{"enero":"01","febrero":"02","marzo":"03","abril":"04","mayo":"05","junio":"06","julio":"07","agosto":"08","septiembre":"09","setiembre":"09","octubre":"10","noviembre":"11","diciembre":"12","a. m.":"AM","p. m.":"PM","a.m.":"AM","p.m.":"PM","a. m.":"AM","p. m.":"PM"},"YAPE_SERVICE_DATE":{"Sept":"09","Set":"09","Ene":"01","Feb":"02","Mar":"03","Abr":"04","May":"05","Jun":"06","Jul":"07","Ago":"08","Sep":"09","Oct":"10","Nov":"11","Dic":"12","a. m.":"AM","p. m.":"PM","a.m.":"AM","p.m.":"PM"},"MONTHS_ES_SHORT":{"Ene":"01","Feb":"02","Mar":"03","Abr":"04","May":"05","Jun":"06","Jul":"07","Ago":"08","Sep":"09","Oct":"10","Nov":"11","Dic":"12"}};

  const templates = [{"code":"BBVA_EXPENSES_DEBIT_CARD","bankCode":"BBVA","enabled":true,"shortDescription":"Consumo con tarjeta","description":"Consumo con tarjeta BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["Has realizado un consumo con tu tarjeta BBVA"]},"extraction":{"recipient":{"regex":"Comercio\\s*:?\\s*(.+?)(?=\\s+(?:Monto|Fecha|Forma|Este))","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s*:?\\s*([0-9]+(?:[.,][0-9]{2})?)\\s*Moneda\\s*:?\\s*(PEN|USD|S/|US\\$)","amountGroup":1,"currencyGroup":2},"date":{"regex":"Fecha\\s*:?\\s*(\\d{2}/\\d{2}/\\d{4})\\s*Hora\\s*:?\\s*(\\d{2}:\\d{2}:\\d{2})","mode":"SPLIT_DATE_TIME","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","pattern":"dd/MM/yyyy HH:mm:ss","locale":"es-PE","zoneId":"America/Lima"}},"direction":"EXPENSE"},{"code":"BBVA_EXPENSES_PLIN","bankCode":"BBVA","enabled":true,"shortDescription":"PLIN","description":"Transferencia PLIN BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["Constancia de operación transferencia PLIN"]},"extraction":{"recipient":{"regex":"Plineaste\\s*(?:S/|\\$)\\s*[0-9.,]+\\s*a\\s+(.+?)(?=\\s+Detalles)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Plineaste\\s*(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{1,2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha y hora:\\s*(\\d+ de \\w+, \\d{4} \\d{2}:\\d{2})","group":1,"mode":"LOCAL_DATE_TIME","pattern":"d 'de' MM, yyyy HH:mm","locale":"es-PE","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"BBVA_EXPENSES_PLIN_MERCHANT_QR","bankCode":"BBVA","enabled":true,"shortDescription":"PLIN QR","description":"Pago a comercio con QR BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["BBVA - Constancia de pago a comercios con QR","Constancia de pago a comercios con QR"]},"extraction":{"recipient":{"regex":"Comercio\\s+(.+?)(?=\\s+Forma de pago)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha(?:\\s+de\\s+la\\s+operación|\\s+y\\s+hora)?\\s*(\\d{1,2} de \\p{L}+, \\d{4}(?: \\d{2}:\\d{2})?)","group":1,"mode":"LOCAL_DATE","pattern":"d 'de' MM, yyyy","locale":"es-PE","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"BBVA_EXPENSES_SERVICE_PAYMENT","bankCode":"BBVA","enabled":true,"shortDescription":"Pago de servicios","description":"Pago de servicios BBVA","gmail":{"from":"procesos@bbva.com.pe","subjects":["BBVA - Constancia Pago de servicios"]},"extraction":{"recipient":{"regex":"Nombre\\s+(?:de\\s+)?servicio\\s+(.+?)(?=\\s+Descripción)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha y hora de la operación\\s*(\\d{2}\\s+\\w+,\\s+\\d{4}\\s+\\d{2}:\\d{2})","group":1,"mode":"LOCAL_DATE_TIME","pattern":"dd MM, yyyy HH:mm","locale":"es-PE","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"IBK_EXPENSES_PLIN","bankCode":"IBK","enabled":true,"shortDescription":"PLIN","description":"Pago Plin Interbank","gmail":{"from":"servicioalcliente@netinterbank.com.pe","subjects":["Constancia de Pago Plin"]},"extraction":{"recipient":{"regex":"Destinatario\\s*:?\\s*(.+?)(?=\\s+Destino)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(?:Moneda\\s*y\\s*monto|Monto\\s*y\\s*moneda)\\s*:?\\s*(S/|\\$)\\s*([0-9]+(?:[.,][0-9]{2})?)","currencyGroup":1,"amountGroup":2},"date":{"regex":"(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4}\\s+\\d{2}:\\d{2}\\s+(?:AM|PM))","group":1,"mode":"LOCAL_DATE_TIME","pattern":"d MM yyyy hh:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"MONTHS_ES_SHORT"}},"direction":"EXPENSE"},{"code":"BCP_EXPENSES_DEBIT_CARD","bankCode":"BCP","enabled":true,"shortDescription":"YAPE","description":"Consumo con Tarjeta de Débito BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Realizaste un consumo con tu Tarjeta de Débito BCP - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"Empresa\\s+(.+?)(?=\\s+N[úu]mero\\s+de\\s+operaci[oó]n)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"(?:Total\\s+del\\s+consumo|Realizaste\\s+un\\s+consumo\\s+de)\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"BCP_EXPENSES_OTHER_BANKS","bankCode":"BCP","enabled":true,"shortDescription":"Transferencia a otro banco","description":"Transferencia desde BCP a otro banco","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Constancia de Transferencia a Otros Bancos - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"Enviado\\s+a\\s*:?\\s*(.+?)(?=\\s+(?:\\*{2,}\\s*\\d+|Banco\\s+destino|Moneda|Desde)\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Total\\s+cobrado\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"BCP_EXPENSES_THIRD_PARTY_TRANSFER","bankCode":"BCP","enabled":true,"shortDescription":"Transferencia BCP","description":"Transferencia a terceros BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Constancia de Transferencia a Terceros BCP - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"Enviado\\s+a\\s*:?\\s*(.+?)(?=\\s+(?:\\*{2,}\\s*\\d+|Banco\\s+destino|Moneda|Desde)\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s+transferido\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"BCP_EXPENSES_YAPE","bankCode":"BCP","enabled":true,"shortDescription":"YAPE","description":"Transferencia Yape","gmail":{"from":"notificaciones@yape.pe","subjects":["Por tu seguridad, te notificaremos por cada yapeo que realices"]},"extraction":{"recipient":{"regex":"Nombre\\s+del\\s+Beneficiario\\s*:?\\s*(.+?)(?=\\s+N(?:[°ºo]\\.?|[úu]mero)\\s+de\\s+operaci[oó]n\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s+de\\s+yapeo\\s*\\*?\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s+de\\s+la\\s+operaci[oó]n\\s*:?\\s*(\\d{1,2}\\s+\\p{L}+\\s+\\d{4})\\s*[-\\u2013\\u2014]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.[ \\u202F]?M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d MM uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"BCP_EXPENSES_YAPE_PAYMENT","bankCode":"BCP","enabled":true,"shortDescription":"Pago con Yape","description":"Pago a un comercio con Yape","gmail":{"from":"notificaciones@yape.pe","subjects":["Pago exitoso"]},"extraction":{"recipient":{"regex":"Tu\\s+pago\\s+en\\s+(.+?)(?=\\s+fue\\s+exitoso\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"Monto\\s+total\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+\\p{L}+\\s+\\d{4})\\s*[-\\u2013\\u2014]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.[ \\u202F]?M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d MM uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"direction":"EXPENSE"},{"code":"EFECTIVA_EXPENSES_TRANSFER","bankCode":"EFECTIVA","enabled":true,"shortDescription":"Transferencia Efectiva","description":"Transferencia a otro banco desde Financiera Efectiva","gmail":{"from":"notificaciones@efectiva.com.pe","subjects":["Constancia de operación - Transferencia a otros bancos"]},"extraction":{"recipient":{"regex":"Transfiriendo\\s+a\\s*:?\\s*(.+?)(?=\\s+(?:[0-9]{6,}\\s+)?Cuenta\\s+Origen\\b)","group":1,"defaultValue":"UNKNOWN"},"amountCurrency":{"regex":"\\bMonto\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"\\bFecha\\s*:?\\s*(\\d{2}/\\d{2}/\\d{4})\\s+Hora\\s*:?\\s*(\\d{1,2}:\\d{2}\\s+(?:AM|PM))\\b","mode":"SPLIT_DATE_TIME","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","pattern":"dd/MM/uuuu h:mm a","locale":"en","zoneId":"America/Lima"}},"direction":"EXPENSE"},{"code":"BCP_EXPENSES_ATM_WITHDRAWAL","bankCode":"BCP","direction":"EXPENSE","enabled":true,"shortDescription":"Retiro en cajero","description":"Retiro en cajero BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Realizaste un retiro en un cajero automático BCP - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"(Retiro)(?=\\s+Fecha\\s+y\\s+hora)","group":1,"defaultValue":"Retiro en cajero"},"amountCurrency":{"regex":"(?:Importe|Montos?)\\s+Total\\s+Retirado\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.\\s*M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BCP_EXPENSES_SERVICE_PAYMENT","bankCode":"BCP","direction":"EXPENSE","enabled":true,"shortDescription":"Pago de servicio","description":"Pago de servicio BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["ENVIO AUTOMATICO - CONSTANCIA DE PAGO DE SERVICIO - BANCA MOVIL BCP"]},"extraction":{"recipient":{"regex":"Empresa\\s*:?\\s*(.+?)(?=\\s+Servicio\\b)","group":1,"defaultValue":"Pago de servicio"},"amountCurrency":{"regex":"Monto\\s+total\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(?:\\p{L}+\\s*,\\s*)?(\\d{1,2}\\s+\\p{L}+\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.\\s*M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d MM uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}}},{"code":"BCP_EXPENSES_YAPE_SERVICE_PAYMENT","bankCode":"BCP","direction":"EXPENSE","enabled":true,"shortDescription":"Pago de servicio con Yape","description":"Pago de servicio con Yape BCP","gmail":{"from":"notificaciones@yape.pe","subjects":["Tu yapeo de servicio ha sido confirmado"]},"extraction":{"recipient":{"regex":"Empresa\\s*:?\\s*(.+?)(?=\\s+Servicio\\b)","group":1,"defaultValue":"Pago de servicio con Yape"},"amountCurrency":{"regex":"\\b(?:(?:Monto|Importe)\\s+(?:(?:total\\s+)?pagado|(?:del|de\\s+tu)\\s+pago|total)|Total\\s+pagado)\\s*:?\\s*(?=(?:(?:[0-9]{1,3}(?:[ ,][0-9]{3})+\\.[0-9]{1,2}|[0-9]{1,3}(?:[ .][0-9]{3})+,[0-9]{1,2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])\\s*)?((?:PEN|USD|US\\s*\\$|S\\s*/|\\$)))(?:(?:(?:PEN|USD|US\\s*\\$|S\\s*/|\\$))\\.?\\s*)?((?:[0-9]{1,3}(?:[ ,][0-9]{3})+\\.[0-9]{1,2}|[0-9]{1,3}(?:[ .][0-9]{3})+,[0-9]{1,2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,]))","currencyGroup":1,"amountGroup":2},"date":{"regex":"\\bFecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+(?:sept|\\p{L}{3})\\.?,?\\s+\\d{4})\\s*[-\\u2013\\u2014]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.\\s*M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d MM[.][,] uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"YAPE_SERVICE_DATE"}}},{"code":"BCP_INCOMES_ATM_DEPOSIT","bankCode":"BCP","direction":"INCOME","enabled":true,"shortDescription":"Depósito en cajero","description":"Depósito en cajero BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Recibiste un depósito en tu cuenta a través de un cajero automático BCP - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"(Dep[óo]sito\\s+en\\s+cuenta)(?=\\s+Fecha\\s+y\\s+hora)","group":1,"defaultValue":"Depósito en cajero"},"amountCurrency":{"regex":"Monto\\s+Total\\s+Abonado\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.\\s*M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"incomeType":"TRANSFER"},{"code":"BCP_INCOMES_YAPE","bankCode":"BCP","direction":"INCOME","enabled":true,"shortDescription":"Yape recibido","description":"Yape recibido BCP","gmail":{"from":"notificaciones@notificacionesbcp.com.pe","subjects":["Constancia de recepción de Yapeo a celular BCP - Servicio de Notificaciones BCP"]},"extraction":{"recipient":{"regex":"Recibiste\\s+un\\s+yapeo\\s+de\\s+(?:S/|US\\$|\\$)\\s*[0-9.,]+\\s+de\\s+(.+?)(?=\\.\\s+Por)","group":1,"defaultValue":"Yape recibido"},"amountCurrency":{"regex":"Monto\\s+Recibido\\s*:?\\s*(S/|US\\$|\\$|PEN|USD)\\.?\\s*([0-9]{1,3}(?:,[0-9]{3})+\\.[0-9]{2}|[0-9]+(?:[.,][0-9]{1,2})?)(?![\\d.,])","currencyGroup":1,"amountGroup":2},"date":{"regex":"Fecha\\s+y\\s+hora\\s*:?\\s*(\\d{1,2}\\s+de\\s+\\p{L}+\\s+de\\s+\\d{4})\\s*[-\\u2013]\\s*(\\d{1,2}:\\d{2}\\s+(?:[AP]\\.\\s*M\\.|AM|PM))(?!\\p{L})","dateGroup":1,"timeGroup":2,"dateTimeSeparator":" ","mode":"SPLIT_DATE_TIME","pattern":"d 'de' MM 'de' uuuu h:mm a","locale":"en","zoneId":"America/Lima","replacementsRef":"DATES_ES_FULL"}},"incomeType":"TRANSFER"}];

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

      const formerCode = template.bankCode + "_" + template.code
        .slice(template.bankCode.length + 1)
        .replace(/^(EXPENSES|INCOMES)_/, "");
      const former = collection.findOne({ code: formerCode });
      const sameReceipt = !former || (
        former.gmail?.from === template.gmail.from &&
        JSON.stringify(former.gmail?.subjects) === JSON.stringify(template.gmail.subjects)
      );
      if (sameReceipt) {
        if (former?.enabled && (former.direction ?? "EXPENSE") === template.direction) {
          collection.updateOne(
            { _id: former._id },
            { $set: { enabled: false, updatedAt: template.updatedAt } }
          );
        }
        const movements = db.getCollection(template.direction === "INCOME" ? "incomes" : "expenses");
        movements.updateMany(
          { "detail.source": formerCode, gmailMessageId: { $type: "string" } },
          { $set: { "detail.source": template.code } }
        );
      }

      print("Upserted bank receipt template: " + template.code);
    });

  print("Bank receipt templates were generated successfully.");
}());
