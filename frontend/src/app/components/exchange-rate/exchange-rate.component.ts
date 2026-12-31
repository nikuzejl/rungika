import { RECIPIENT_BANKS } from 'src/app/helpers/recipient-banks'
import { transferCost } from 'src/app/helpers/transfer-cost'
import { Component } from '@angular/core'
import { FormGroup, FormControl, Validators } from '@angular/forms'
import { CurrencyService } from 'src/app/services/currency.service'
import { Router } from '@angular/router'
import { TransactionService } from 'src/app/services/transaction.service'

@Component({
    selector: 'app-exchange-rate',
    templateUrl: './exchange-rate.component.html',
    styleUrls: ['./exchange-rate.component.css'],
    standalone: false
})
export class ExchangeRateComponent {
  readonly banks = RECIPIENT_BANKS

  get cost() {
    return transferCost(this.form.value.amount)
  }

  readonly destinations = {
    Burundi: {
      currency: 'BIF', flag: 'BI', wallets: ['Ecocash', 'Lumicash'],
      providers: [...this.banks['Burundi'], 'COOPEC', 'R\u00e9gie Nationale des Postes']
    },
    Rwanda: {
      currency: 'RWF', flag: 'RW', wallets: ['MTN MoMo', 'Airtel'],
      providers: [...this.banks['Rwanda'], 'SACCO']
    }
  }
  country: keyof typeof this.destinations = 'Burundi'

  get destination() {
    return this.destinations[this.country]
  }

  changeCountry() {
    this.country = this.form.value.destinationCountry
    this.repeat = null
    this.form.patchValue({ toCurrency: this.destination.currency })
    this.selectMethod('')
    this.onCurrencyChange()
  }

  private readonly standardMethods = [
    { name: 'Bank Transfer', icon: 'account_balance' },
    { name: 'Cash Pickup', icon: 'storefront' }
  ]
  private readonly localMethods = [
    { name: 'Mobile money', icon: 'phone_iphone' },
    ...this.standardMethods
  ]

  get allowsWallet() {
    return this.toCurrency === this.destination.currency
  }

  get methods() {
    return this.allowsWallet ? this.localMethods : this.standardMethods
  }

  method = ''
  repeat = this.router.currentNavigation()?.extras.state?.['sendAgain'] ? this.transactionService.repeat : null

  selectMethod(method: string) {
    this.method = method
    const bank = this.form.controls['recipientBankName']
    bank.setValidators(method === 'Bank Transfer' ? Validators.required : null)
    const pickup = this.form.controls['pickupLocation']
    pickup.setValidators(method === 'Cash Pickup' ? Validators.required : null)
    this.form.patchValue({
      receiveMethod: method === 'Mobile money' ? '' : method,
      recipientBankName: '',
      pickupLocation: ''
    })
  }

  maxSendAmount = 10000.00
  form!: FormGroup
  fromCurrency:string = "USD"
  toCurrency:string = "BIF"
  rate = 0.0
  programmaticUpdate = false
  exchangeRateError: any[] = []
  isLoadingRates = true

  constructor(
    private router: Router,
    private currencyService: CurrencyService,
    private transactionService: TransactionService) { }

  ngOnInit() {
    this.exchangeRateError[0] = false
    this.isLoadingRates = true
    this.currencyService.initializeRates()
      .then(() => {
        if (this.repeat) {
          this.fromCurrency = this.repeat.fromCurrency
          this.toCurrency = this.repeat.toCurrency
          this.country = this.repeat.destinationCountry ?? (this.toCurrency === 'RWF' ? 'Rwanda' : 'Burundi')
        }
        this.createForm()
        this.onCurrencyChange()
        if (this.repeat) {
          this.form.patchValue({amount: this.repeat.amount})
          const method = this.repeat.receiveMethod
          if (this.allowsWallet && this.destination.wallets.includes(method)) {
            this.selectMethod('Mobile money')
            this.form.patchValue({ receiveMethod: method })
          } else if (this.methods.some(m => m.name === method)) {
            this.selectMethod(method)
          }
        }
        this.isLoadingRates = false
      })
      .catch(error => {
        this.exchangeRateError[0] = true
        this.isLoadingRates = false
        console.error('Failed to initialize currencies', error)
      })
  }

  onCurrencyChange() {
    const {fromCurrency, toCurrency, amount} = this.form.getRawValue()
    this.toCurrency = toCurrency
    if (!this.allowsWallet && this.method === 'Mobile money') {
      this.selectMethod('')
    }
    this.fromCurrency = fromCurrency
    this.rate = this.currencyService.getRate(fromCurrency, toCurrency) || 0
    this.exchangeRateError[0] = !(this.rate > 0)
    if (amount) this.updateForm('amount', amount)
  }

  createForm() {
    this.form = new FormGroup({
      'fromCurrency': new FormControl(this.fromCurrency),
      'toCurrency': new FormControl(this.toCurrency),
      recipientBankName: new FormControl(''),
      pickupLocation: new FormControl(''),
      destinationCountry: new FormControl(this.country, Validators.required),
      'amount': new FormControl('', [
        Validators.required,
        Validators.pattern(/^\d+(\.\d{1,2})?$/),
        Validators.max(this.maxSendAmount),
        Validators.min(10.00)
      ]),
      'convertedAmount': new FormControl('', [
        Validators.required,
        Validators.pattern(/^\d+(\.\d{1,2})?$/)]),
      'receiveMethod': new FormControl(null, [Validators.required])
    })

    this.updateFormAmounts('amount')
    this.updateFormAmounts('convertedAmount')
  }

  updateFormAmounts(changedField: string) {
    this.form.get(changedField)!.valueChanges.subscribe(updatedValue => {
      if (!this.programmaticUpdate) {
        this.programmaticUpdate = true
        if (!updatedValue) {
          this.updateForm(changedField === 'amount' ? 'convertedAmount' : 'amount', '')
        } else if (changedField == 'amount') {
          this.updateForm('convertedAmount', (updatedValue * this.rate).toFixed(2))
        }
        else if (changedField == 'convertedAmount') {
          this.updateForm('amount', (updatedValue / this.rate).toFixed(2))
        }
        this.programmaticUpdate = false
      }
    })
  }

  updateForm(fieldName: string, value: any) {
    this.form.get(fieldName)!.setValue(value)
  }

  goToRecipientDetails() {
    if (this.form.valid) {
      this.transactionService.setTransactionDetails(this.form)
      this.transactionService.repeat = this.repeat
      this.router.navigate(['/recipient-details'])
    } else {
      console.log('Invalid form' + this.form)
    }
  }
}
