import { Injectable } from '@angular/core';

@Injectable({
  providedIn: 'root'
})
export class CurrencyService {
  currencies: Map<string, number> = new Map();
  fromCurrencies = ["USD", "CAD"];
  toCurrencies = ["BIF", "RWF", "USD"];
  failedToFindExchangeRate = false;
  private readonly exchangeRateUrl = 'https://open.er-api.com/v6/latest/';

  async initializeRates() {
    try {
      const exchangeRates = await this.getExchangeRates(this.fromCurrencies, this.toCurrencies);
      console.log('Exchange rates fetched successfully:', exchangeRates);

      this.currencies.clear();
      for (const [currencyPair, rate] of exchangeRates.entries()) {
        console.log(`Exchange rate for ${currencyPair}:`, rate);
        this.currencies.set(currencyPair, rate);
      }
    } catch (error) {
      this.failedToFindExchangeRate = true;
      console.error('Error in initializeRates:', error);
      throw error; // Propagate the error to the caller
    }
  }

  async getExchangeRates(fromCurrencies: string[], toCurrencies: string[]): Promise<Map<string, number>> {
    const rates = new Map<string, number>();
    await Promise.all(fromCurrencies.map(async from => {
      const response = await fetch(this.exchangeRateUrl + from);
      if (!response.ok) throw new Error("Could not load rates for " + from);
      const data = await response.json();
      for (const to of toCurrencies) {
        const rate = from === to ? 1 : this.extractExchangeRate(data, to);
        if (!rate || rate <= 0) throw new Error("Missing rate for " + from + "/" + to);
        rates.set(this.getCurrencyPairKey(from, to), rate);
      }
    }));
    return rates;
  }

  private extractExchangeRate(data: any, toCurrency: string): number | undefined {
    if (typeof data === 'number') {
      return data;
    }

    return [
      data?.rate,
      data?.conversionRate,
      data?.rates?.[toCurrency],
      data?.conversion_rates?.[toCurrency]
    ].find((rate): rate is number => typeof rate === 'number');
  }

  private getCurrencyPairKey(from: string, to: string) {
    return `${from}:${to}`;
  }

  getRate(from: string, to: string) {
    const rate = this.currencies.get(this.getCurrencyPairKey(from, to));
    return rate;
  }
}
