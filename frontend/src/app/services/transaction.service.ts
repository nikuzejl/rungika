import { Injectable } from '@angular/core';

export interface RepeatTransfer {
  fromCurrency: string
  toCurrency: string
  destinationCountry?: 'Burundi' | 'Rwanda'
  amount: number
  receiveMethod: string
  recipientFirstName: string
  recipientLastName: string
  recipientPhone: string
}

@Injectable({
  providedIn: 'root'
})
export class TransactionService {
  repeat: RepeatTransfer | null = null
  sendAmount = 0.0
  receiveAmount = 0.0
  receiveMethod = ""
  transactionDetails:any

  constructor() { }

  setTransactionDetails(transactionDetails:any) {
    this.transactionDetails = transactionDetails
  }

  getTransactionDetails() {
    return this.transactionDetails
  }
}
